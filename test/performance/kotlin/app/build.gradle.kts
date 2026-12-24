plugins {
    kotlin("jvm") version "2.1.21"
    application
}

repositories {
    mavenCentral()
}

dependencies {
    // the client of Java: its version is the CLIENT_VERSION of the Dockerfile
    implementation("io.github.lambda-orm:data-gateway-client:${property("clientVersion")}")
}

application {
    mainClass.set("app.MainKt")
}
