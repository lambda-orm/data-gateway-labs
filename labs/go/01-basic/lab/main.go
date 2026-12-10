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
	// Connect to the schema lab of the gateway, with the API key of the .env
	client, err := gateway.Connect(ctx, "http://localhost:9291/lab", gateway.WithAPIKey(os.Getenv("LAB_API_KEY")))
	if err != nil {
		log.Fatal(err)
	}
	defer client.Close()

	// The countries of data.json, with their states, read into the model that dgw build generated
	text, err := os.ReadFile("data.json")
	if err != nil {
		log.Fatal(err)
	}
	var countries []domain.Country
	if err := json.Unmarshal(text, &countries); err != nil {
		log.Fatal(err)
	}
	if _, err := client.Execute(ctx, "Countries.bulkInsert().include(p => p.states)", countries, nil); err != nil {
		log.Fatal(err)
	}

	// The states of Argentina whose name starts with C: the query is a text of λORM, its rows are read into the model
	query := "Countries.filter(p => p.iso3 == 'ARG').include(p => p.states.map(p => p.name).filter(p => p.name.startsWith('C')))"
	result, err := gateway.ExecuteInto[[]domain.Country](ctx, client, query, nil, nil)
	if err != nil {
		log.Fatal(err)
	}
	for _, country := range result {
		fmt.Printf("%s (%s)\n", country.Name, country.Iso3)
		for _, state := range country.States {
			fmt.Printf("  %s\n", state.Name)
		}
	}

	// Delete all the records
	for _, query := range []string{"States.deleteAll()", "Countries.deleteAll()"} {
		if _, err := client.Execute(ctx, query, nil, nil); err != nil {
			log.Fatal(err)
		}
	}
}
