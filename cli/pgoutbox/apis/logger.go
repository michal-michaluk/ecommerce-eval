package apis

import (
	"log/slog"
	"os"
)

// LoggerLevel is a slog level name.
type LoggerLevel string

const (
	LoggerLevelDebug LoggerLevel = "debug"
	LoggerLevelInfo  LoggerLevel = "info"
	LoggerLevelWarn  LoggerLevel = "warn"
	LoggerLevelError LoggerLevel = "error"
)

// Logger is the log configuration.
type Logger struct {
	Level LoggerLevel `yaml:"level"`
	Fmt   string      `yaml:"fmt"`
}

// valid reports whether the level is one this package understands. An empty
// level is valid and means info.
func (l LoggerLevel) valid() bool {
	switch l {
	case "", LoggerLevelDebug, LoggerLevelInfo, LoggerLevelWarn, LoggerLevelError:
		return true
	}

	return false
}

// InitSlog builds the process logger, json unless logger.fmt says text.
func InitSlog(cfg Logger, version string) *slog.Logger {
	opt := slog.HandlerOptions{Level: slog.LevelInfo}

	switch cfg.Level {
	case LoggerLevelDebug:
		opt.Level = slog.LevelDebug
	case LoggerLevelWarn:
		opt.Level = slog.LevelWarn
	case LoggerLevelError:
		opt.Level = slog.LevelError
	}

	var handler slog.Handler

	if cfg.Fmt == "text" {
		handler = slog.NewTextHandler(os.Stdout, &opt)
	} else {
		handler = slog.NewJSONHandler(os.Stdout, &opt)
	}

	return slog.New(handler).With("version", version)
}
