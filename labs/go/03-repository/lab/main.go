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

	// the repositories that dgw build generated work on the connection to the gateway
	countries := domain.NewCountryRepository(client)
	states := domain.NewStateRepository(client)

	// insert a country with its states
	country := domain.Country{Name: "Argentina", Iso3: "ARG", States: []domain.State{{Id: 1, Name: "Bs As"}, {Id: 2, Name: "Cordoba"}}}
	if _, err := countries.Insert(ctx, country, "p => p.states"); err != nil {
		log.Fatal(err)
	}
	inserted, err := countries.Query().Filter("p => p.iso3 == iso3").Include("p => p.states").First(ctx, map[string]any{"iso3": "ARG"})
	if err != nil {
		log.Fatal(err)
	}
	text, _ := json.Marshal(inserted)
	fmt.Println(string(text))

	// get it, change its name and update it
	arg, err := countries.Query().Filter("p => p.iso3 == 'ARG'").First(ctx, nil)
	if err != nil || arg == nil {
		log.Fatal("ARG is not there ", err)
	}
	fmt.Printf("name is %s\n", arg.Name)
	original := arg.Name
	arg.Name = arg.Name + "1"
	if _, err := countries.Update(ctx, *arg); err != nil {
		log.Fatal(err)
	}

	// get it modified, and set its name back
	modified, err := countries.Query().Filter("p => p.iso3 == 'ARG'").First(ctx, nil)
	if err != nil || modified == nil {
		log.Fatal("ARG is not there ", err)
	}
	fmt.Printf("name is %s\n", modified.Name)
	modified.Name = original
	if _, err := countries.Update(ctx, *modified); err != nil {
		log.Fatal(err)
	}

	// delete its states and it
	if _, err := states.Query().Filter("p => p.countryCode == 'ARG'").DeleteAll(ctx, nil); err != nil {
		log.Fatal(err)
	}
	if _, err := countries.Delete(ctx, *modified); err != nil {
		log.Fatal(err)
	}
	left, err := countries.List(ctx, nil)
	if err != nil {
		log.Fatal(err)
	}
	fmt.Printf("countries left: %d\n", len(left))
}
