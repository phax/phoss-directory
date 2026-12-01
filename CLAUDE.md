# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

**phoss-directory** is the official Peppol Directory (PD) — a secure, searchable registry for Peppol e-delivery network participants. Production instance: https://directory.peppol.eu

## Build Commands

Requires Java 25 and Apache Maven 3.x. May also need the latest SNAPSHOT of [ph-oton](https://github.com/phax/ph-oton).

All modules run inside the Directory server itself and are compiled for Java 25. The client libraries that third
parties compile against live in the separate repository https://github.com/phax/peppol-directory-client and keep the
Java 17 baseline there.

```bash
# Build entire project
mvn clean install

# Run all tests
mvn test

# Run a single test class
mvn test -pl phoss-directory-indexer-lucene -Dtest=PDLuceneTest

# Run a single test method
mvn test -pl phoss-directory-indexer-lucene -Dtest=PDLuceneTest#testBasic
```

## Module Architecture

Five Maven modules under the parent POM (`com.helger:phoss-directory-parent-pom`):

- **phoss-directory-indexer** — REST service that receives indexing requests from SMPs (requires Peppol SMP client certificate). Queries SMP data directly and stores it in a search index. Contains **no** search index implementation itself — it defines the search engine independent `IPDIndex` abstraction (package `com.helger.pd.indexer.searchindex`) and resolves the implementation via the SPI `IPDIndexProviderSPI` and the configuration property `searchindex.type`. Core classes: `PDStorageManager`, `PDStoredBusinessEntity`, `PDIndexFactory`.

- **phoss-directory-indexer-lucene** — the **Apache Lucene 8.x** implementation of `IPDIndex` (`searchindex.type=lucene`, the default). Core classes: `PDLucene`, `PDLuceneIndex`.

- **phoss-directory-indexer-opensearch** — the **AWS OpenSearch** implementation of `IPDIndex` (`searchindex.type=opensearch`), based on the official `opensearch-java` client. See `docs/opensearch.md`.

- **phoss-directory-indexer-conformance** — the engine independent conformance test suite (`AbstractPDIndexConformanceTest`, `AbstractPDStorageManagerConformanceTest`) that every `IPDIndex` implementation must pass. Its test base classes live in `src/main/java`, so they can be reused.

- **phoss-directory-publisher** — WAR web application providing search UI and REST API. Built on **ph-oton** (web framework) with Bootstrap 5. Handles bulk exports (XML/JSON/CSV) streamed to **AWS S3**. Deployed to Tomcat 10.x or Jetty 11.x (Jakarta EE 9 / Servlet 5.0). `/ping` (Photon `PingPongServlet`, answers `pong`) is the health check used by the Docker `HEALTHCHECK` of `Dockerfile-from-GitHub-Release`, which always downloads the WAR of the build argument `VERSION` (required) from the GitHub release. Built and pushed with `docker/build-all.sh [version]` (amd64 + arm64, tags `<version>` and `latest`; default is a constant in the script - bump it on release).

The client libraries were part of this repository up to and including v0.19.1 and now live in
https://github.com/phax/peppol-directory-client as `com.helger.peppol.directory:peppol-directory-client`,
`-searchapi` and `-searchclient`. Nothing in this repository depends on them.

## Key Frameworks & Libraries

- **ph-commons / ph-oton** — Helger's commons and web framework (core infrastructure)
- **peppol-commons** — Peppol protocol specifications and identifier handling
- **Apache Lucene 8.11.x** — Full-text search indexing (indexer module)
- **Jersey 3.1.x** — JAX-RS REST implementation
- **JAXB** — XML/JSON marshalling with code generation from XSD schemas
- **AWS SDK v2** — S3 integration for export files
- **JSpecify** — Null-safety annotations

## Code Generation

- JAXB classes are generated from XSD schemas via `jaxb-maven-plugin` into `generated/` directories
- JS/CSS minification via `ph-jscompress-maven-plugin` and `ph-csscompress-maven-plugin` in the publisher module

## Package Structure

All modules use the `com.helger.pd` base package:
- `com.helger.pd.indexer.*` — indexer (clientcert, searchindex, storage, rest, mgr, reindex, job) plus the separate modules `com.helger.pd.indexer.lucene`, `com.helger.pd.indexer.opensearch` and `com.helger.pd.indexer.conformance`
- `com.helger.pd.publisher.*` — publisher (servlet, ui, app, search, exportall, aws)

## CI/CD

GitHub Actions workflow (`.github/workflows/maven.yml`) tests on Java 25 and 26; snapshots are deployed from the Java 25 job. LocalStack is used for S3 integration testing.
