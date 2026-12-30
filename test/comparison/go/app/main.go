// Runs one case of raw/cases.json (the variable CASE) with its variant: client or gorm.
// The same steps as the programs of the other languages: a warm-up, the executions, and a line of JSON for each one.
package main

import (
	"context"
	"encoding/json"
	"fmt"
	"log"
	"math"
	"os"
	"regexp"
	"slices"
	"strconv"
	"sync"
	"time"
)

const (
	raw = "/results/raw"
	// the connections and the plans need executions before the times are the ones of a program that is already running
	warmRuns = 5
	warmTime = 5 * time.Second
	warmMost = 20 * time.Second
)

var quick = os.Getenv("QUICK") == "1"

type query struct {
	ID    string         `json:"id"`
	Shape string         `json:"shape"`
	Query string         `json:"query"`
	Data  map[string]any `json:"data"`
	Size  int            `json:"size"`
	Key   string         `json:"key"`
}

type testCase struct {
	query
	Variant     string  `json:"variant"`
	Keys        int     `json:"keys"`
	Repeat      int     `json:"repeat"`
	Threads     int     `json:"threads"`
	WarmSeconds int     `json:"warmSeconds"`
	Seconds     int     `json:"seconds"`
	Operations  []query `json:"operations"`
}

type result struct {
	Rows     int
	Checksum float64
}

func (r *result) add(other result) {
	r.Rows += other.Rows
	r.Checksum += other.Checksum
}

// a variant. key is 0 when the query has none
type reader interface {
	read(ctx context.Context, q *query, key int) (result, error)
	trips() int64
	close()
}

func check(err error) {
	if err != nil {
		log.Fatal(err)
	}
}

func write(c *testCase, line map[string]any) {
	line["id"] = c.ID
	file, err := os.OpenFile(raw+"/results.jsonl", os.O_APPEND|os.O_CREATE|os.O_WRONLY, 0o644)
	check(err)
	defer file.Close()
	check(json.NewEncoder(file).Encode(line))
}

func number(path, pattern string) float64 {
	text, err := os.ReadFile(path)
	check(err)
	n, err := strconv.ParseFloat(regexp.MustCompile(pattern).FindStringSubmatch(string(text))[1], 64)
	check(err)
	return n
}

// the CPU that the container has used, in milliseconds
func cpu() float64 { return number("/sys/fs/cgroup/cpu.stat", `usage_usec (\d+)`) / 1000 }

func millis(d time.Duration) float64 { return float64(d.Nanoseconds()) / 1e6 }

// the nth key of the orders of TPC-H, that uses 8 of each 32: 1 to 7, 32 to 39, 64 to 71…
func orderKey(n int) int { return n/8*32 + n%8 }

func at(sorted []float64, p float64) float64 {
	if len(sorted) == 0 {
		return 0
	}
	return sorted[max(0, int(math.Ceil(float64(len(sorted))*p))-1)]
}

func execute(ctx context.Context, r reader, c *testCase) (all result, err error) {
	if c.Keys == 0 {
		return r.read(ctx, &c.query, 0)
	}
	for i := 1; i <= c.Keys; i++ {
		one, err := r.read(ctx, &c.query, orderKey(i))
		if err != nil {
			return all, err
		}
		all.add(one)
	}
	return all, nil
}

func end(c *testCase, start time.Time, executions int, cpuEach, trips float64) {
	write(c, map[string]any{"end": true, "workMs": millis(time.Since(start)), "executions": executions, "cpuEachMs": cpuEach, "trips": trips,
		"peakKb": number("/proc/self/status", `VmHWM:\s+(\d+)`), "cpuMs": cpu()})
}

func timed(ctx context.Context, r reader, c *testCase) error {
	start, executions, repeat := time.Now(), 0, c.Repeat
	if quick {
		repeat = 1
	}
	for executions < 1 || (!quick && time.Since(start) < warmMost && (executions < warmRuns || time.Since(start) < warmTime)) {
		if _, err := execute(ctx, r, c); err != nil {
			return err
		}
		executions++
	}
	used, trips := cpu(), r.trips()
	for run := 1; run <= repeat; run++ {
		begin := time.Now()
		found, err := execute(ctx, r, c)
		if err != nil {
			return err
		}
		ms := millis(time.Since(begin))
		write(c, map[string]any{"run": run, "error": nil, "ms": ms, "firstMs": ms, "rows": found.Rows, "checksum": found.Checksum})
	}
	end(c, start, executions+repeat, (cpu()-used)/float64(repeat), float64(r.trips()-trips)/float64(repeat))
	return nil
}

type call struct {
	query    *query
	key      int
	expected result
}

type loaded struct {
	times         []float64
	wrong, failed int
	err           error
	ms            float64
}

func load(ctx context.Context, r reader, c *testCase, seconds int, calls []call) (all loaded) {
	if quick {
		seconds = 1
	}
	var wait sync.WaitGroup
	var lock sync.Mutex
	start, limit := time.Now(), time.Duration(seconds)*time.Second
	for t := range c.Threads {
		wait.Go(func() {
			var own loaded
			// each goroutine begins at another call. 7 and the calls have no common divisor
			for i := t * len(calls) / c.Threads; time.Since(start) < limit; i++ {
				one := &calls[i*7%len(calls)]
				begin := time.Now()
				found, err := r.read(ctx, one.query, one.key)
				if err != nil {
					own.failed++
					own.err = err
				} else if math.Abs(found.Checksum-one.expected.Checksum) > 1e-6*math.Max(1, math.Abs(one.expected.Checksum)) {
					own.wrong++
				}
				own.times = append(own.times, millis(time.Since(begin)))
			}
			lock.Lock()
			defer lock.Unlock()
			all.times = append(all.times, own.times...)
			all.wrong += own.wrong
			all.failed += own.failed
			if own.err != nil {
				all.err = own.err
			}
		})
	}
	wait.Wait()
	all.ms = millis(time.Since(start))
	return all
}

func concurrent(ctx context.Context, r reader, c *testCase) error {
	start := time.Now()
	var calls []call
	for i := 1; i <= c.Keys; i++ {
		for o := range c.Operations {
			q, key := &c.Operations[o], 3*(i-1)+1
			if q.Key == "order" {
				key = orderKey(i)
			}
			calls = append(calls, call{query: q, key: key})
		}
	}
	// each call once: their total is compared with the one of DuckDB, and each later call with its own
	var total result
	for i := range calls {
		found, err := r.read(ctx, calls[i].query, calls[i].key)
		if err != nil {
			return err
		}
		calls[i].expected = found
		total.add(found)
	}
	warm := len(load(ctx, r, c, c.WarmSeconds, calls).times)
	used, trips := cpu(), r.trips()
	found := load(ctx, r, c, c.Seconds, calls)
	spent, count := cpu()-used, float64(len(found.times))
	slices.Sort(found.times)
	var problem any
	if found.err != nil {
		problem = map[string]any{"code": "failed", "message": found.err.Error()}
	}
	p50 := at(found.times, 0.5)
	write(c, map[string]any{"run": 1, "error": problem, "ms": p50, "firstMs": p50, "rows": total.Rows, "checksum": total.Checksum,
		"calls": len(found.times), "callsPerSecond": count / found.ms * 1000, "wrong": found.wrong, "failed": found.failed, "p50": p50,
		"p95": at(found.times, 0.95), "p99": at(found.times, 0.99), "programCores": spent / found.ms})
	end(c, start, len(calls)+warm+len(found.times), spent/count, float64(r.trips()-trips)/count)
	return nil
}

func run(ctx context.Context, c *testCase) error {
	open := map[string]func(context.Context) (reader, error){"client": openClient, "gorm": openGorm}[c.Variant]
	if open == nil {
		return fmt.Errorf("no variant %s", c.Variant)
	}
	r, err := open(ctx)
	if err != nil {
		return err
	}
	defer r.close()
	if c.Threads > 0 {
		return concurrent(ctx, r, c)
	}
	return timed(ctx, r, c)
}

func main() {
	text, err := os.ReadFile(raw + "/cases.json")
	check(err)
	var cases []testCase
	check(json.Unmarshal(text, &cases))
	i := slices.IndexFunc(cases, func(c testCase) bool { return c.ID == os.Getenv("CASE") })
	if err := run(context.Background(), &cases[i]); err != nil {
		write(&cases[i], map[string]any{"run": 1, "ms": 0, "error": map[string]any{"code": "failed", "message": err.Error()}})
	}
}
