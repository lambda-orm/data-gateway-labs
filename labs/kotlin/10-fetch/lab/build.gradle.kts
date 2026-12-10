plugins {
    kotlin("jvm") version "2.1.21"
    application
}

repositories {
    mavenCentral()
}

dependencies {
    // the client of the gateway (the one of Java): its latest version from 0.6.0
    implementation("io.github.lambda-orm:data-gateway-client:[0.6.0,)")
}

application {
    mainClass.set("lab.MainKt")
}
