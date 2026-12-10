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

// show prints a result as JSON
func show(title string, result any) {
	text, _ := json.MarshalIndent(result, "", "  ")
	fmt.Printf("%s\n%s\n", title, text)
}

func main() {
	ctx := context.Background()
	client, err := gateway.Connect(ctx, "http://localhost:9291/lab", gateway.WithAPIKey(os.Getenv("LAB_API_KEY")))
	if err != nil {
		log.Fatal(err)
	}
	defer client.Close()

	text, err := os.ReadFile("data.json")
	if err != nil {
		log.Fatal(err)
	}
	var data []domain.Country
	if err := json.Unmarshal(text, &data); err != nil {
		log.Fatal(err)
	}
	if _, err := client.Execute(ctx, "Countries.bulkInsert().include(p => p.states)", data, nil); err != nil {
		log.Fatal(err)
	}

	// 3 countries with the name of their states, read into the model
	countries, err := gateway.ExecuteInto[[]domain.Country](ctx, client,
		"Countries.include(p => p.states.map(p => p.name)).sort(p => p.name).page(1, 3)", nil, nil)
	if err != nil {
		log.Fatal(err)
	}
	show("3 countries with their states", countries)

	// 2 countries with some fields of their states
	countries, err = gateway.ExecuteInto[[]domain.Country](ctx, client,
		"Countries.include(p => p.states.map(p => [p.name, p.latitude, p.longitude])).sort(p => p.name).page(1, 2)", nil, nil)
	if err != nil {
		log.Fatal(err)
	}
	show("2 countries with some fields of their states", countries)

	// a map answers its own shape: a struct of the program
	type byRegion struct {
		Region string `json:"region"`
		Count  int    `json:"count"`
	}
	regions, err := gateway.ExecuteInto[[]byRegion](ctx, client,
		"Countries.map(p => { region: p.region, count: count(p.iso3) }).sort(p => desc(p.count))", nil, nil)
	if err != nil {
		log.Fatal(err)
	}
	show("The number of countries by region", regions)

	// a query with variables: the countries of a region
	inRegion, err := client.Execute(ctx, "Countries.filter(p => p.region == region).map(p => p.name).sort(p => p.name).page(1, 5)",
		map[string]any{"region": "Oceania"}, nil)
	if err != nil {
		log.Fatal(err)
	}
	show("5 countries of Oceania", inRegion)

	for _, query := range []string{"States.deleteAll()", "Countries.deleteAll()"} {
		if _, err := client.Execute(ctx, query, nil, nil); err != nil {
			log.Fatal(err)
		}
	}
}
