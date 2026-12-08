package transaction

import (
	"encoding/hex"
	"fmt"
	"strings"
)

// decodeBytea turns the text form pgoutput sends for a bytea column back into
// the bytes the service wrote, so the published value is byte-identical to the
// row. The server emits the hex form (`\x7b22...`) unless bytea_output was
// changed; any other form is refused rather than published as text.
func decodeBytea(s string) ([]byte, error) {
	if !strings.HasPrefix(s, `\x`) {
		return nil, fmt.Errorf("bytea is not in hex output format (\\x...): %q", s)
	}

	raw, err := hex.DecodeString(s[2:])
	if err != nil {
		return nil, fmt.Errorf("decode bytea hex: %w", err)
	}

	return raw, nil
}
