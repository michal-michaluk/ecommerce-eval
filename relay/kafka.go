package main

import (
	"context"
	"errors"
	"fmt"
	"log/slog"
	"os"
	"sort"
	"strings"
	"time"

	"github.com/shani8615/go-outbox"
	"github.com/twmb/franz-go/pkg/kadm"
	"github.com/twmb/franz-go/pkg/kgo"
)

func admin(brokers string) (*kadm.Client, func(), error) {
	cl, err := kgo.NewClient(kgo.SeedBrokers(strings.Split(brokers, ",")...))
	if err != nil {
		return nil, nil, err
	}
	return kadm.NewClient(cl), cl.Close, nil
}

// ensureTopics declares every configured topic that is missing. A topic counts
// as present only when the broker reports no error for it, so a stale or
// partially created topic is still created.
func ensureTopics(cfg config) error {
	ctx := context.Background()
	adm, closeFn, err := admin(cfg.Brokers)
	if err != nil {
		return err
	}
	defer closeFn()

	for _, t := range cfg.Topics {
		listed, err := adm.ListTopics(ctx, t.Name)
		if err != nil {
			return fmt.Errorf("list topic %s: %w", t.Name, err)
		}
		if detail, ok := listed[t.Name]; ok && detail.Err == nil {
			slog.Info("topic-present", slog.String("topic", t.Name), slog.Int("partitions", len(detail.Partitions)))
			continue
		}
		policy := t.Cleanup
		if _, err := adm.CreateTopic(ctx, t.Partitions, 1, map[string]*string{"cleanup.policy": &policy}, t.Name); err != nil {
			return fmt.Errorf("create topic %s: %w", t.Name, err)
		}
		slog.Info("topic-created", slog.String("topic", t.Name), slog.Int("partitions", int(t.Partitions)),
			slog.String("cleanup.policy", t.Cleanup))
	}
	return nil
}

// probeTopics reads the topics back from the broker: partitions and the
// cleanup.policy actually in force, which is the only proof compaction was set.
func probeTopics(cfg config) error {
	ctx := context.Background()
	adm, closeFn, err := admin(cfg.Brokers)
	if err != nil {
		return err
	}
	defer closeFn()

	for _, t := range cfg.Topics {
		listed, err := adm.ListTopics(ctx, t.Name)
		if err != nil {
			return fmt.Errorf("list topic %s: %w", t.Name, err)
		}
		detail, ok := listed[t.Name]
		if !ok {
			return fmt.Errorf("topic %s missing from the broker metadata", t.Name)
		}
		parts := make([]string, 0, len(detail.Partitions))
		for _, p := range detail.Partitions {
			parts = append(parts, fmt.Sprint(p.Partition))
		}
		sort.Strings(parts)
		fmt.Printf("topic=%s partitions=%d err=%v\n", t.Name, len(detail.Partitions), detail.Err)
		if detail.Err != nil {
			continue
		}
		rcs, err := adm.DescribeTopicConfigs(ctx, t.Name)
		if err != nil {
			return fmt.Errorf("describe configs %s: %w", t.Name, err)
		}
		for _, rc := range rcs {
			if rc.Err != nil {
				return fmt.Errorf("describe configs %s: %w", rc.Name, rc.Err)
			}
			for _, c := range rc.Configs {
				if c.Key != "cleanup.policy" {
					continue
				}
				if c.Value == nil {
					return fmt.Errorf("cleanup.policy has no value on %s", rc.Name)
				}
				fmt.Printf("broker-config topic=%s cleanup.policy=%s source=%v\n", rc.Name, *c.Value, c.Source)
			}
		}
	}
	return nil
}

// consumeTopics prints every record from the beginning, the same fields as
// `kcat -C -o beginning -e -f '%k %p %o\n'`, plus the value.
func consumeTopics(cfg config) error {
	for _, t := range cfg.Topics {
		if err := consumeTopic(cfg.Brokers, t.Name); err != nil {
			return err
		}
	}
	return nil
}

func consumeTopic(brokers, topic string) error {
	ctx, cancel := context.WithTimeout(context.Background(), 15*time.Second)
	defer cancel()
	cl, err := kgo.NewClient(
		kgo.SeedBrokers(strings.Split(brokers, ",")...),
		kgo.ConsumeTopics(topic),
		kgo.ConsumeResetOffset(kgo.NewOffset().AtStart()),
	)
	if err != nil {
		return err
	}
	defer cl.Close()

	idle := time.NewTimer(3 * time.Second)
	defer idle.Stop()
	total := 0
	for {
		select {
		case <-idle.C:
			fmt.Printf("topic=%s records-read=%d\n", topic, total)
			return nil
		default:
		}
		fetchCtx, cancel := context.WithTimeout(ctx, time.Second)
		fetches := cl.PollFetches(fetchCtx)
		cancel()
		for _, e := range fetches.Errors() {
			if !errors.Is(e.Err, context.DeadlineExceeded) && !errors.Is(e.Err, context.Canceled) {
				fmt.Fprintf(os.Stderr, "fetch error: %v\n", e.Err)
			}
		}
		if n := fetches.NumRecords(); n > 0 {
			total += n
			idle.Reset(3 * time.Second)
		}
		fetches.EachRecord(func(r *kgo.Record) {
			fmt.Printf("%s %d %d %s\n", r.Key, r.Partition, r.Offset, r.Value)
		})
	}
}

// publisher sends one outbox row per record: key = msg.Key, value = msg.Payload,
// acknowledged by the broker before Publish returns.
type publisher struct {
	cl *kgo.Client
}

func newPublisher(brokers string) (*publisher, error) {
	cl, err := kgo.NewClient(
		kgo.SeedBrokers(strings.Split(brokers, ",")...),
		kgo.RequiredAcks(kgo.AllISRAcks()),
		kgo.MaxProduceRequestsInflightPerBroker(1),
		kgo.RecordDeliveryTimeout(5*time.Second),
		kgo.RequestTimeoutOverhead(5*time.Second),
		kgo.ProduceRequestTimeout(5*time.Second),
		kgo.RetryBackoffFn(func(int) time.Duration { return 200 * time.Millisecond }),
	)
	if err != nil {
		return nil, err
	}
	return &publisher{cl: cl}, nil
}

func (p *publisher) Publish(ctx context.Context, m outbox.Message) error {
	rec := &kgo.Record{Topic: m.Topic, Key: []byte(m.Key), Value: m.Payload}
	for k, v := range m.Headers {
		rec.Headers = append(rec.Headers, kgo.RecordHeader{Key: k, Value: []byte(v)})
	}
	return p.cl.ProduceSync(ctx, rec).FirstErr()
}

func (p *publisher) close() { p.cl.Close() }
