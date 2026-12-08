package listener

import (
	"context"
	"testing"

	"github.com/jackc/pgx/v5"
	"github.com/stretchr/testify/assert"
	"github.com/stretchr/testify/require"
)

// stubConn answers the preflight's queries from a script, in the order the
// preflight issues them: wal_level, publication count, relation, coverage.
type stubConn struct {
	rows     []pgx.Row
	closed   bool
	queries  []string
	answered int
}

func (s *stubConn) QueryRow(_ context.Context, sql string, _ ...any) pgx.Row {
	s.queries = append(s.queries, sql)

	if s.answered >= len(s.rows) {
		return stubRow{err: pgx.ErrNoRows}
	}

	row := s.rows[s.answered]
	s.answered++

	return row
}

func (s *stubConn) IsClosed() bool                { return s.closed }
func (s *stubConn) Close(_ context.Context) error { return nil }

type stubRow struct {
	scan func(dest ...any) error
	err  error
}

func (r stubRow) Scan(dest ...any) error {
	if r.err != nil {
		return r.err
	}

	return r.scan(dest...)
}

func textRow(value string) stubRow {
	return stubRow{scan: func(dest ...any) error {
		*(dest[0].(*string)) = value

		return nil
	}}
}

func intRow(value int) stubRow {
	return stubRow{scan: func(dest ...any) error {
		*(dest[0].(*int)) = value

		return nil
	}}
}

func relationRow(schema, name string) stubRow {
	return stubRow{scan: func(dest ...any) error {
		*(dest[0].(*string)) = schema
		*(dest[1].(*string)) = name

		return nil
	}}
}

func boolRow(value bool) stubRow {
	return stubRow{scan: func(dest ...any) error {
		*(dest[0].(*bool)) = value

		return nil
	}}
}

func TestRepositoryImpl_Preflight(t *testing.T) {
	tests := []struct {
		name    string
		rows    []pgx.Row
		want    string
		wantErr string
	}{
		{
			name: "ready",
			rows: []pgx.Row{
				textRow("logical"),
				intRow(1),
				relationRow("public", "outbox"),
				boolRow(true),
			},
			want: "public.outbox",
		},
		{
			name:    "wal_level is not logical",
			rows:    []pgx.Row{textRow("replica")},
			wantErr: `wal_level is "replica", not "logical"`,
		},
		{
			name:    "publication does not exist",
			rows:    []pgx.Row{textRow("logical"), intRow(0)},
			wantErr: `publication "pgoutbox" does not exist`,
		},
		{
			name: "table does not exist",
			rows: []pgx.Row{
				textRow("logical"),
				intRow(1),
				stubRow{err: pgx.ErrNoRows},
			},
			wantErr: `table "outbox" does not exist`,
		},
		{
			name: "publication does not cover the table",
			rows: []pgx.Row{
				textRow("logical"),
				intRow(1),
				relationRow("public", "outbox"),
				boolRow(false),
			},
			wantErr: `publication "pgoutbox" does not publish table "public.outbox"`,
		},
	}

	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			repository := &RepositoryImpl{conn: &stubConn{rows: tt.rows}}

			relation, err := repository.Preflight(context.Background(), "pgoutbox", "outbox")
			if tt.wantErr != "" {
				require.Error(t, err)
				assert.Contains(t, err.Error(), tt.wantErr)
				assert.Empty(t, relation)

				return
			}

			require.NoError(t, err)
			assert.Equal(t, tt.want, relation)
		})
	}
}
