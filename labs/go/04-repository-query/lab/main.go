package main

import (
	"context"
	"encoding/json"
	"fmt"
	"log"
	"os"

	gateway "github.com/lambda-orm/data-gateway/packages/client-go"

	"lab/countries/domain"
)

func main() {
	ctx := context.Background()
	client, err := gateway.Connect(ctx, "http://localhost:9291/lab", gateway.WithAPIKey(os.Getenv("LAB_API_KEY")))
	if err != nil {
		log.Fatal(err)
	}
	defer client.Close()

	countries := domain.NewCountryRepository(client)
	text, err := os.ReadFile("data.json")
	if err != nil {
		log.Fatal(err)
	}
	var data []domain.Country
	if err := json.Unmarshal(text, &data); err != nil {
		log.Fatal(err)
	}
	// a query of the repository, built by its clauses: the countries with their states
	if _, err := countries.Query().Include("p => p.states").BulkInsert(ctx, data); err != nil {
		log.Fatal(err)
	}

	// the countries that start with A, as country and code, sorted: a map answers its own shape
	type row struct {
		Country string `json:"country"`
		Code    string `json:"code"`
	}
	query := countries.Query().
		Filter("p => p.name.startsWith('A')").
		Map("p => { country: p.name, code: p.iso3 }").
		Sort("p => p.country")
	fmt.Println(query.Text())
	rows, err := gateway.ExecuteInto[[]row](ctx, client, query.Text(), nil, nil)
	if err != nil {
		log.Fatal(err)
	}
	for _, r := range rows {
		fmt.Printf("%s %s\n", r.Code, r.Country)
	}

	// the first country that starts with a letter, with its states that start with B
	first, err := countries.Query().
		Filter("p => p.name.startsWith(letter)").
		Include("p => p.states.filter(s => s.name.startsWith('B'))").
		Sort("p => p.name").
		First(ctx, map[string]any{"letter": "B"})
	if err != nil || first == nil {
		log.Fatal("no country that starts with B ", err)
	}
	fmt.Printf("%s: %d states that start with B\n", first.Name, len(first.States))

	// delete everything
	if _, err := domain.NewStateRepository(client).Query().DeleteAll(ctx, nil); err != nil {
		log.Fatal(err)
	}
	deleted, err := countries.Query().DeleteAll(ctx, nil)
	if err != nil {
		log.Fatal(err)
	}
	fmt.Printf("countries deleted: %d\n", deleted)
}
