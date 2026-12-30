plugins {
    id("java")
    kotlin("jvm")
    kotlin("plugin.spring")
    kotlin("plugin.jpa")
    id("org.springframework.boot")
    id("io.spring.dependency-management")
    id("com.diffplug.spotless")
    id("io.github.ben-manes.versions")
    kotlin("kapt")
    kotlin("plugin.lombok")
}

extra["tomcat.version"] = "11.0.29"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

repositories {
    mavenCentral()
}

dependencies {

    constraints {
        val nettyVersion = "4.2.22.Final"
        implementation("io.netty:netty-codec:$nettyVersion")
        implementation("io.netty:netty-codec-http:$nettyVersion")
        implementation("io.netty:netty-codec-http2:$nettyVersion")
        implementation("io.netty:netty-handler:$nettyVersion")
        implementation("io.netty:netty-common:$nettyVersion")
        implementation("io.netty:netty-buffer:$nettyVersion")
        implementation("io.netty:netty-transport:$nettyVersion")
        implementation("io.netty:netty-resolver:$nettyVersion")

        implementation("org.apache.logging.log4j:log4j-to-slf4j:2.26.1")

        // Fixes High Severity Uncontrolled Recursion in Commons Lang
        implementation("org.apache.commons:commons-lang3:3.22.0")
        // Fixes CVE-2024-25710 and CVE-2024-26308
        testImplementation("org.apache.commons:commons-compress:1.28.0") {
            because("Fixes Infinite loop (CVE-2024-25710) and Resource Allocation (CVE-2024-26308)")
        }
    }

    // Project Modules
    implementation(project(":domain"))
    implementation(project(":infrastructure"))

    // Spring Boot Starters (Versions managed by Parent/BOM)
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-aspectj")
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-security")

    // Database & Infrastructure
    // Upgraded from 42.7.12 to fix SNYK-JAVA-ORGPOSTGRESQL-20571163 (High - Not Failing Securely)
    runtimeOnly("org.postgresql:postgresql:42.7.15")
    implementation("org.springframework.boot:spring-boot-starter-liquibase")

    // Monitoring
    implementation("io.micrometer:micrometer-registry-prometheus")
    implementation("io.micrometer:micrometer-tracing-bridge-otel")
    implementation("net.logstash.logback:logstash-logback-encoder:9.0")

    // API Documentation (OpenAPI 3)
    implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:3.2.1")

    //Jackson
    implementation("tools.jackson.module:jackson-module-kotlin")

    // Security & JWT
    implementation("org.springframework.boot:spring-boot-starter-oauth2-client")
    implementation("io.jsonwebtoken:jjwt-api:0.13.0")
    runtimeOnly("io.jsonwebtoken:jjwt-impl:0.13.0")
    runtimeOnly("io.jsonwebtoken:jjwt-jackson:0.13.0")

    // Utilities
    compileOnly("org.projectlombok:lombok:1.18.48")
    annotationProcessor("org.projectlombok:lombok:1.18.48")
    implementation(kotlin("stdlib"))

    // Testing
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.restdocs:spring-restdocs-mockmvc")
    testImplementation("org.springframework.security:spring-security-test")
    testImplementation("io.mockk:mockk:1.14.13")

    kapt("org.springframework.boot:spring-boot-configuration-processor")

    implementation("org.jetbrains.kotlin:kotlin-reflect")
    testImplementation(kotlin("test"))

    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-postgresql")
}

tasks.test {
    useJUnitPlatform()
}

tasks.processResources {
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

sourceSets {
    main {
        resources {
            srcDir("src/main/resources")
        }
    }
}

tasks.named<com.github.benmanes.gradle.versions.updates.DependencyUpdatesTask>("dependencyUpdates").configure {
    rejectVersionIf {
        val unstableKeywords = listOf("alpha", "beta", "rc", "cr", "m", "preview", "b", "ea")
        unstableKeywords.any { candidate.version.lowercase().contains(it) }
    }
}
kapt {
    keepJavacAnnotationProcessors = true
}