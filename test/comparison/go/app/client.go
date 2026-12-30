package main

import (
	"context"
	"fmt"
	"maps"
	"net/http"
	"os"
	"sync/atomic"
	"time"

	gateway "github.com/lambda-orm/data-gateway/packages/client-go"
)

// λORM with its client: the query of λORM, as it is in the case, read into structs
type clientReader struct {
	client   *gateway.Client
	requests atomic.Int64
}

func openClient(ctx context.Context) (reader, error) {
	// The client uses http.DefaultClient, that keeps only 2 free connections: from 32 callers on it opens and closes so many that
	// the machine has no ports left (cannot assign requested address). It has no option for it, so the program changes the default
	http.DefaultTransport.(*http.Transport).MaxIdleConns = 128
	http.DefaultTransport.(*http.Transport).MaxIdleConnsPerHost = 128
	client, err := gateway.Connect(ctx, os.Getenv("DATA_GATEWAY_URL"),
		gateway.WithAPIKey(os.Getenv("DATA_GATEWAY_API_KEY")), gateway.WithTimeout(10*time.Minute))
	return &clientReader{client: client}, err
}

func rows[T any](ctx context.Context, r *clientReader, q *query, key int, value func(*T) float64) (result, error) {
	data := maps.Clone(q.Data)
	if key != 0 {
		if data == nil {
			data = map[string]any{}
		}
		data["key"] = key
	}
	found, err := gateway.ExecuteInto[[]T](ctx, r.client, q.Query, data, nil)
	return use(found, value), err
}

func (r *clientReader) read(ctx context.Context, q *query, key int) (result, error) {
	r.requests.Add(1)
	switch q.Shape {
	case "line":
		return rows(ctx, r, q, key, lineValue)
	case "stream":
		return r.stream(ctx, q)
	case "price":
		return rows(ctx, r, q, key, priceValue)
	case "find", "order":
		return rows(ctx, r, q, key, orderValue)
	case "orderCustomer":
		return rows(ctx, r, q, key, orderCustomerValue)
	case "orderLines":
		return rows(ctx, r, q, key, orderLinesValue)
	case "orderFull":
		return rows(ctx, r, q, key, orderFullValue)
	case "chain":
		return rows(ctx, r, q, key, chainValue)
	case "tree":
		return rows(ctx, r, q, key, treeValue)
	case "deep":
		return rows(ctx, r, q, key, deepValue)
	case "detail":
		return rows(ctx, r, q, key, detailValue)
	case "top":
		return rows(ctx, r, q, key, topValue)
	case "pricing":
		return rows(ctx, r, q, key, pricingValue)
	case "nation":
		return rows(ctx, r, q, key, nationValue)
	case "customerTotal":
		return rows(ctx, r, q, key, customerValue)
	case "status":
		return rows(ctx, r, q, key, statusValue)
	case "partLine":
		return rows(ctx, r, q, key, partLineValue)
	}
	return result{}, fmt.Errorf("no shape %s", q.Shape)
}

func (r *clientReader) stream(ctx context.Context, q *query) (all result, err error) {
	stream, err := r.client.Stream(ctx, q.Query, q.Data, nil)
	if err != nil {
		return all, err
	}
	defer stream.Close()
	for stream.Next() {
		var batch []LineItem
		if err := stream.Decode(&batch); err != nil {
			return all, err
		}
		all.add(use(batch, lineValue))
	}
	return all, stream.Err()
}

func (r *clientReader) trips() int64 { return r.requests.Load() }
func (r *clientReader) close()       { r.client.Close() }
