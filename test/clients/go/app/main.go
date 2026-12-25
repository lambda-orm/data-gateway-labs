// Runs the cases of raw/cases.json with the client of Go: one line of results.jsonl per execution. It does not decide
// whether a result is right: that is the step report.
package main

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"log"
	"math"
	"os"
	"time"

	gateway "github.com/lambda-orm/data-gateway/packages/client-go"
)

const raw = "/results/raw"

type step struct {
	Operation string                `json:"operation"`
	Query     string                `json:"query"`
	Data      json.RawMessage       `json:"data"`
	Options   *gateway.QueryOptions `json:"options"`
}

type testCase struct {
	step
	ID      string `json:"id"`
	Repeat  int    `json:"repeat"`
	Setup   []step `json:"setup"`
	Verify  []step `json:"verify"`
	Cleanup []step `json:"cleanup"`
}

type problem struct {
	Code    string `json:"code"`
	Message string `json:"message"`
}

type line struct {
	ID     string          `json:"id"`
	Step   string          `json:"step"`
	Run    int             `json:"run"`
	Ms     float64         `json:"ms"`
	Rows   *int            `json:"rows"`
	Result json.RawMessage `json:"result"`
	Error  *problem        `json:"error"`
}

func call(ctx context.Context, client *gateway.Client, s step) (json.RawMessage, error) {
	var data any
	if s.Data != nil {
		data = s.Data
	}
	switch s.Operation {
	case "executeScript":
		return gateway.ExecuteScriptInto[json.RawMessage](ctx, client, s.Query, data, nil)
	case "stream":
		stream, err := client.Stream(ctx, s.Query, data, s.Options)
		if err != nil {
			return nil, err
		}
		defer stream.Close()
		rows := []json.RawMessage{}
		for stream.Next() {
			rows = append(rows, stream.Batch()...)
		}
		if err := stream.Err(); err != nil {
			return nil, err
		}
		return json.Marshal(rows)
	default:
		return gateway.ExecuteInto[json.RawMessage](ctx, client, s.Query, data, nil)
	}
}

func execute(ctx context.Context, client *gateway.Client, s step) line {
	start := time.Now()
	result, err := call(ctx, client, s)
	l := line{Ms: math.Round(float64(time.Since(start).Microseconds())/10) / 100}
	if err != nil {
		l.Error = &problem{Code: "unknown", Message: err.Error()}
		var e *gateway.Error
		if errors.As(err, &e) {
			l.Error.Code = string(e.Code)
		}
		return l
	}
	var rows []json.RawMessage
	if json.Unmarshal(result, &rows) == nil && rows != nil {
		n := len(rows)
		l.Rows = &n
	}
	l.Result = result
	return l
}

func main() {
	ctx := context.Background()
	text, err := os.ReadFile(raw + "/cases.json")
	if err != nil {
		log.Fatal(err)
	}
	var cases []testCase
	if err := json.Unmarshal(text, &cases); err != nil {
		log.Fatal(err)
	}
	client, err := gateway.Connect(ctx, os.Getenv("DATA_GATEWAY_URL"),
		gateway.WithAPIKey(os.Getenv("DATA_GATEWAY_API_KEY")), gateway.WithTimeout(time.Minute))
	if err != nil {
		log.Fatal(err)
	}
	defer client.Close()
	file, err := os.Create(raw + "/results.jsonl")
	if err != nil {
		log.Fatal(err)
	}
	defer file.Close()
	out := json.NewEncoder(file)
	write := func(id, name string, run int, l line) {
		l.ID, l.Step, l.Run = id, name, run
		if err := out.Encode(l); err != nil {
			log.Fatal(err)
		}
	}
	steps := func(id, name string, list []step) bool {
		ok := true
		for i, s := range list {
			l := execute(ctx, client, s)
			ok = ok && l.Error == nil
			if name == "setup" {
				l.Result = nil
			}
			write(id, name, i+1, l)
		}
		return ok
	}
	for n, c := range cases {
		if steps(c.ID, "setup", c.Setup) {
			var l line
			// the warm-up doesn't count, unless it fails: then the case is not repeated
			if c.Repeat > 1 {
				l = execute(ctx, client, c.step)
			}
			for run := 1; run <= max(c.Repeat, 1); run++ {
				if l.Error == nil {
					l = execute(ctx, client, c.step)
				}
				write(c.ID, "run", run, l)
				if l.Error != nil {
					break
				}
			}
			steps(c.ID, "verify", c.Verify)
		}
		steps(c.ID, "cleanup", c.Cleanup)
		fmt.Printf("[%d/%d] %s\n", n+1, len(cases), c.ID)
	}
}
