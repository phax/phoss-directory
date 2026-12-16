# phoss-directory

<!-- ph-badge-start -->
[![Sonatype Central](https://maven-badges.sml.io/sonatype-central/com.helger/phoss-directory-parent-pom/badge.svg)](https://maven-badges.sml.io/sonatype-central/com.helger/phoss-directory-parent-pom/)
[![javadoc](https://javadoc.io/badge2/com.helger/phoss-directory-indexer/javadoc.svg)](https://javadoc.io/doc/com.helger/phoss-directory-indexer)

> If this project saved you some time or made your day a little easier, a star would mean a lot — it helps others find it too.
<!-- ph-badge-end -->

The official Peppol Directory (PD; https://directory.peppol.eu).

This project is part of my Peppol solution stack. See https://github.com/phax/peppol for other components and libraries in that area.
 
This project is split into the following sub-projects:
* `phoss-directory-indexer` - the PD indexer part (requires Java 25 since v0.17.0)
* `phoss-directory-publisher` - the PD publisher web application (requires Java 25 since v0.17.0)

The Java client libraries for the Directory live in https://github.com/phax/peppol-directory-client - see
  [PD Client and PD Search Client](#pd-client-and-pd-search-client) for the changed Maven coordinates

Previous modules:
* `phoss-directory-businesscard` - the common Business Card API - until v0.12.3; then moved to com.helger.peppol:peppol-directory-businesscard in https://github.com/phax/peppol-commons 
* `phoss-directory-client` - a client library to be added to SMP servers to force indexing in the PD - until v0.19.1; then moved to com.helger.peppol.directory:peppol-directory-client in https://github.com/phax/peppol-directory-client
* `phoss-directory-searchapi` - a library with the data structures and the constants of the Directory search REST API - until v0.19.1; then moved to com.helger.peppol.directory:peppol-directory-searchapi in https://github.com/phax/peppol-directory-client
* `phoss-directory-searchclient` - a client library to query the Directory search REST API - until v0.19.1; then moved to com.helger.peppol.directory:peppol-directory-searchclient in https://github.com/phax/peppol-directory-client
  
* Production version is available at https://directory.peppol.eu (for Peppol)
    * It can only handle participants registered at the SML
    * For the indexing REST API, a client certificate (SMP production) is needed 
* Test version is available at https://test-directory.peppol.eu
    * It can only handle participants registered at the SMK
    * For the indexing REST API, a client certificate (SMP test) is needed

# Building requirements

To build the PD software you need at least Java 25 and Apache Maven 3.x.

All modules only ever run inside the Directory server itself and are compiled for Java 25.

Additionally to the contained projects you *MAY* need the latest SNAPSHOT of [ph-oton](https://github.com/phax/ph-oton) as part of your build environment.

# PD Client and PD Search Client

The Java client libraries were part of this project up to and including v0.19.1 and moved to
  https://github.com/phax/peppol-directory-client with v0.20.0.
They are continued there as v1.0.0 with new Maven coordinates - the source code, all package names and all class names
  are unchanged, so only the POM of a consuming project needs to be touched:

| up to v0.19.1 (this project) | since v1.0.0 (peppol-directory-client) |
|---|---|
| `com.helger:phoss-directory-client` | `com.helger.peppol.directory:peppol-directory-client` |
| `com.helger:phoss-directory-searchapi` | `com.helger.peppol.directory:peppol-directory-searchapi` |
| `com.helger:phoss-directory-searchclient` | `com.helger.peppol.directory:peppol-directory-searchclient` |
| `com.helger:phoss-directory-parent-pom` (BOM import) | `com.helger.peppol.directory:peppol-directory-client-parent-pom` |

The old artifacts stay available on Maven Central in their released versions, but they will not receive updates any more.
The documentation of the PD Client - especially the `pdclient.*` configuration properties - and of the PD Search Client
  is now contained in the README of https://github.com/phax/peppol-directory-client

# PD Indexer

The PD Indexer is a REST component that is responsible for taking indexing requests from SMPs and processes them in a queue 
(Peppol SMP client certificate required).
Only the Peppol participant identifiers are taken and the PD Indexer is responsible for querying the respective SMP data directly.
Therefore the respective SMP must have the appropriate `Extension` element of the service group filled with the business 
  information metadata as required by PD.
Please see the [PD specification](https://docs.peppol.eu/edelivery/directory/PEPPOL-EDN-Directory-1.1.1-2020-10-15.pdf) 
  for a detailed description of the required data format as well as for the REST interface.

## Indexer Parallelism Configuration

**Configuration properties:**

* **`indexer.maxparallel`** - The number of work items that are indexed in parallel, and therefore the number of SMP queries that are performed in parallel. Defaults to `4`.

Handling a single work item is dominated by waiting for the SMP to respond and not by CPU usage, and since v0.17.0 the
  indexing threads are virtual threads.
This value may therefore be raised way beyond the number of available cores.
Be aware that raising it directly increases the request rate that the Directory puts on the SMPs of the network.

## Indexer Shadowing Configuration

The PD Indexer supports shadowing of indexing requests to a downstream replicator service for migration purposes (e.g., PD2 migration). 
When enabled, successful indexing requests are replicated asynchronously as custom JSON events to a configured downstream URL.

**Configuration properties:**

* **`indexer.shadowing.enabled`** - Enable or disable indexer request shadowing. Defaults to `false`.
* **`indexer.shadowing.url`** - The downstream URL to send shadow events to. Required if shadowing is enabled.
* **`indexer.shadowing.timeout.ms`** - HTTP timeout in milliseconds for shadow requests. Defaults to `5000` (5 seconds).
* **`indexer.shadowing.interval`** - Interval in which the dispatcher job processes the queued events. Defaults to `1m` (1 minute). The value uses the duration grammar (e.g. `30s`, `5m`, `1h 30m`). The deprecated property `indexer.shadowing.interval.seconds` is still evaluated as a fallback.
* **`indexer.shadowing.checkpoint`** - Interval after which the complete shadow event list is written to disk. Defaults to `5m` (5 minutes). The value uses the duration grammar (e.g. `30s`, `5m`, `1h 30m`). The write-ahead log provides durability in between, so a larger value only results in a longer WAL replay on startup.
* **`indexer.shadowing.secret`** - Optional secret string included in the `X-Shadow-Secret` HTTP header for authentication. If not set, no authentication header is sent.

**Shadow event format:**

Shadow events are sent as HTTP POST requests with JSON payload containing:
- `eventId` - Unique UUID for idempotency
- `createdAt` - ISO 8601 timestamp
- `operation` - Operation type (`CREATE_UPDATE` or `DELETE`)
- `participantId` - The participant identifier
- `requestingHost` - The requesting host
- `clientCertificate` - Object containing:
  - `sha256Fingerprint` - SHA-256 fingerprint of the client certificate (primary identity)
  - `subjectDN` - Certificate subject distinguished name
  - `issuerDN` - Certificate issuer distinguished name

**Operational notes:**

- Shadow events are persisted to disk (`shadow-events.xml`) before dispatch for crash safety
- A background job dispatches events at the configured interval (default: every minute)
- Failed events with non-retryable errors (HTTP 4xx) are moved to a dead-letter queue (`failed-shadow-events.xml`)
- Failed events with retryable errors (network issues, HTTP 5xx) remain in the queue for automatic retry
- Shadow failures never affect the original indexing request
- Assumes single application instance per data directory
- Optional authentication via `X-Shadow-Secret` header for securing the downstream endpoint

Example configuration:

```ini
# Indexer shadowing (disabled by default)
indexer.shadowing.enabled=false
indexer.shadowing.url=https://pd2-replicator.example.com/shadow-events
indexer.shadowing.timeout.ms=5000
indexer.shadowing.interval=1m
indexer.shadowing.checkpoint=5m
indexer.shadowing.secret=your-secret-token-here
```


# PD Publisher

The PD Publisher is the publicly accessible web site with listing and search functionality for certain participants.

# News and noteworthy

v0.20.1 - 2026-12-16
* Requires at least ph-commons 12.9.2
* Updated to ph-web 11.5.2
* Updated to ph-oton 10.9.0
* Updated to ph-oton-bootstrap5 1.0.4
* Updated to peppol-commons 13.3.0
    * The SMP service group requests of the indexer no longer wait for an unlimited time if the SMP sends an HTTP `Retry-After` response header - a requested waiting time above 30 seconds now means no retry
* Updated to peppol-shared-ui 0.12.0
* The `Dockerfile-from-GitHub-Release` has no default version any more - the build argument `VERSION` is required (`docker/build-all.sh [version]` passes it); the WAR is downloaded with `ADD` instead of `wget`, and only the extracted WAR is copied into the image (previously the whole `/tmp` of the build stage)
* The Docker image sets `-Djava.security.egd=file:/dev/urandom` and `-XX:InitialRAMPercentage=10 -XX:MinRAMPercentage=50 -XX:MaxRAMPercentage=80`
* Added the health check `/ping` (answers `pong`) to the publisher; the Docker image uses it for its new `HEALTHCHECK`, and carries the OCI labels (`org.opencontainers.image.*`)
* **Security: the Docker image disables the HotSpot Base64 intrinsic (`-XX:-UseBASE64Intrinsics`) as mitigation for CVE-2026-114938 ("Java2Shell").**
* Fixed the nice name display of PINT exact match document types in the UI and in the exports
* Added the new secure page "Export participants by owner" that exports the participant IDs of a single owner (certificate subject without serial number) live as XML, JSON or CSV, in the same layout as the export of all participants
* A generic search for a complete `iso6523-actorid-upis` participant identifier (e.g. `0208:0123456789`) now uses an exact lookup of the participant and of business entities declaring that identifier, instead of an expensive "contains" search over all fields
* Moved the build script `docker-build.sh` to `docker/build-all.sh`.
  The image `phelger/phoss-directory-publisher` is now built for linux/amd64 and linux/arm64 and is also pushed with the version tag (previously only `latest` was pushed)
* `CDirectoryVersion` now reads the version via `BuildVersionInfo` from ph-commons 12.9.2
* Replaced the unmaintained `ratelimitj-inmemory` with the own class `SlidingWindowRateLimiter` from `peppol-shared-api` 0.12.0, which is now a dependency of `phoss-directory-publisher`
    * The search API rate limit is now checked against a real sliding window of 1 second (previously a 2 second window with twice the requests, so a burst of twice the configured requests per second could pass)
    * `SearchRateLimit.rateLimiter ()` now returns `IRateLimiter`
* Updated to eDEC Code Lists v9.8

v0.20.0 - 2026-10-22
* Extracted the client libraries `phoss-directory-client`, `phoss-directory-searchapi` and `phoss-directory-searchclient` into the new repository https://github.com/phax/peppol-directory-client, so that they no longer share the release cycle of the Directory server.
  They are continued there as v1.0.0, with the new Maven group ID `com.helger.peppol.directory` and renamed to `peppol-directory-client`, `peppol-directory-searchapi` and `peppol-directory-searchclient`.
  All package and class names are unchanged
    * SMP servers that import `com.helger:phoss-directory-parent-pom` as a BOM to resolve the version of `phoss-directory-client` need to import `com.helger.peppol.directory:peppol-directory-client-parent-pom` instead
    * This repository now only contains the modules that run inside the Directory server itself, so all of them are compiled for Java 25 and the POM property `java.version.server` was removed
* Updated the predefined document types to include Peppol eDEC Code Lists v9.7
* **Security: the Docker image now blocks the 16 compromised eMudhra intermediate CA certificates.**
  The private keys of 8 eMudhra intermediate CAs were compromised, and each of them is also cross-signed by Sectigo's AAA Certificate Services, which is still trusted by the JDK.
  The Java runtime does not check revocation by default, so outbound HTTPS connections relying on the JDK trust store could accept forged certificates.
  The `Dockerfile` now appends the SHA-256 hashes of all 16 certificates to the JDK `blocked.certs` file.
  The step is skipped if the base image already contains the entries.
  Existing deployments must pull the new image, or add the hashes to the `blocked.certs` file of their own JDK.
  See [phoss-ap #115](https://github.com/phax/phoss-ap/issues/115)

v0.19.1 - 2026-09-28
* Updated top ph-schedlue to 6.2.1 to improve scheduled Job resilience
* Added the new submodule `phoss-directory-searchclient`, that provides a Java client for the Directory search REST API.
  It targets a different audience than `phoss-directory-client` - arbitrary applications that want to query the Directory, instead of SMP servers that push indexing requests - so it is a separate artifact without the SMP client certificate configuration
    * New class `PDSearchClient` performs the HTTP GET on `search/1.0/xml` of a configurable Directory host.
      It needs no client certificate, because the search API is publicly readable
    * New class `PDSearchQuery` collects the query terms per search field plus the paging parameters and builds the URL query string.
      It also parses the "query-terms" attribute of a result list back into a query
    * New class `PDSearchResponseHandler` unmarshals a response into a `ResultListType`, validated against the shipped XML Schema
    * New class `PDSearchRateLimitException` is thrown on HTTP 429 and carries the "Retry-After" value of the server, so that a caller can back off
    * New class `EPDSearchAPIField` in `phoss-directory-searchapi` contains the query parameter names of the search REST API
    * `CPDSearchAPI` contains the new constants `PATH_SEARCH_10`, `OUTPUT_FORMAT_XML`, `OUTPUT_FORMAT_JSON`, `QUERY_PARAM_RESULT_PAGE_INDEX`, `QUERY_PARAM_RESULT_PAGE_COUNT`, `QUERY_PARAM_BEAUTIFY`, `DEFAULT_RESULT_PAGE_INDEX`, `DEFAULT_RESULT_PAGE_COUNT` and `MAX_RESULTS`
* Fixed that an `Error` while re-indexing silently dropped all the work items that were not processed yet.
  `PDIndexerManager.reIndexParticipantDataSynchronously ()` takes all the due items off the re-index list before handling them, but caught a `RuntimeException` per item only - so on an `Error` the remaining items were neither in the re-index list nor in the dead list any more, while they were still counted as "in progress", which blocks the affected participants from ever being indexed again
    * `PDIndexerManager.reIndexParticipantDataSynchronously ()`, `PDIndexerManager.expireOldEntries ()`, `PDIndexerManager._reAddToReIndexListAfterError (...)` and `PDIndexExecutor.executeWorkItem (...)` now catch `Throwable` instead of `RuntimeException` respectively `Exception`

v0.19.0 - 2026-09-24
* Updated to peppol-commons 13.0.0
* The "Re-index all entries now" action of the "Re-Index List" and the "Dead Index List" page now runs as a long running job in the background, instead of in the HTTP thread.
  Such a list may contain tens of thousands of entries, and queueing them one by one scans the re-index and the dead list for every single entry
    * The entries are grouped by their work item type and are queued with `PDIndexerManager.queueWorkItems (...)` - one bulk operation per type - so that the re-index and the dead list are cleaned up in a single pass instead of once per entry
    * The outcome is shown on the "Long running jobs" page, exactly like the one of the participant import and the participant deletion
    * Only a single such job runs at a time per list, guarded by `PDReIndexAllJob.LOCK_REINDEX_LIST` and `PDReIndexAllJob.LOCK_DEAD_LIST`.
      While a job is running, the respective page shows a hint
    * New class `PDReIndexAllJob`
* The common lifecycle of the long running jobs of the publisher - run in a Web Scope, write an audit item for the job start and the job end and release the lock of the triggering page - was moved from `AbstractPDParticipantFileJob` into the new base class `AbstractPDLongRunningJob`, so that jobs that don't work on an uploaded file can use it as well
    * The constants `MAX_RESULT_DETAILS`, `AUDIT_PHASE_START` and `AUDIT_PHASE_END` as well as the methods `getAuditAction (...)`, `appendDetails (...)` and `getMaxResultDetails ()` moved from `AbstractPDParticipantFileJob` to `AbstractPDLongRunningJob`
    * The method `AbstractPDParticipantFileJob.createParticipantJobResult ()` was renamed to `AbstractPDLongRunningJob.createJobResult ()`
    * The new methods `getAuditArgs ()` and `getAuditStartArgs ()` provide the job specific arguments of the audit items, and the new method `onJobFinished ()` is the hook for the job specific cleanup - it is used to delete the uploaded file

v0.18.2 - 2026-09-09
* The country selector of the search page offers all countries known to the Java runtime, sorted alphabetically by their display name, instead of only the countries of the country specific Peppol participant identifier schemes.
  The country that is searched for is the country of a Business Card and is therefore not limited to those schemes
    * The class `HCPeppolCountrySelect` was renamed to `HCCountrySelect` and its method `getAllPeppolCountries ()` to `getAllCountries ()`
    * The list is based on `Locale.getISOCountries ()`.
      The country cache of ph-commons is not used, because it is filled from the available locales and therefore also contains the UN M.49 region codes like `419` (Latin America) that are no countries
* The `GET` requests of the `/export` APIs are answered with HTTP 406 (Not Acceptable) if the client does not accept the GZIP content encoding.
  The export files are huge, so they are only handed out to clients that can take them compressed
    * A request is rejected if its `Accept-Encoding` header is present and does not accept GZIP - like `identity`, `br`, `deflate`, `gzip;q=0`, `*;q=0` or an empty value.
      `gzip`, `x-gzip` and `*` with a quality above 0 are accepted
    * A request without an `Accept-Encoding` header states no preference at all, so according to RFC 9110 section 12.5.3 the choice of the content coding is up to the server.
      Such a request is therefore served and not rejected
    * The check happens before the rate limit is consumed, so a rejected request does not use up one of the few daily download slots
    * The `HEAD` requests, that only deliver the export metadata, are not affected, because their responses carry no content anyway
* The public documentation pages of the publisher now describe multilingual Business Entity names
    * The JSON example of the "REST API documentation" page uses the real structure of the `name` field of a Business Entity - an array of objects with the mandatory field `name` and the optional field `language` - instead of the plain string that was shown before.
      One Business Entity of the example carries its name in two languages, the other ones show the far more common case of a single name without a language
    * The XML example of the same page shows the optional `language` attribute of the `name` element as well
    * The "Export data" page now contains an example of the Business Card JSON export, that includes a Business Entity with a multilingual name, and it documents the fields of the top-level object of that export

v0.18.1 - 2026-09-08
* Fixed several paths that prevented entries of the re-index list from ever being retried
    * The retry period of a re-index work item is now anchored on the moment the item enters the re-index list, instead of on the creation date time of the underlying indexer work item.
      The time an item spent in the indexer work queue - which for a bulk indexing or across a server downtime may exceed `reindex.maxretryhours` - was previously deducted from the retry period, so that such items were moved to the dead list before their first retry was even due
    * `PDIndexerManager.reIndexParticipantDataSynchronously ()` takes all due items off the re-index list before it handles them one by one.
      An unexpected error in a single item aborted the loop, so that all the remaining items of that run were silently lost - neither in the re-index list nor in the dead list, but still in the internal "unique items" list, which blocked the affected participants from ever being indexed again.
      Each item is now handled separately and is put back into the re-index list if it could not be handled.
      The same applies to `PDIndexerManager.expireOldEntries ()` and the dead list
    * `ReIndexWorkItemList.getAndRemoveAllEntries (...)` and `ReIndexWorkItemList.getAndRemoveEntry (...)` searched the items outside of the write lock that removed them.
      A concurrent removal - e.g. from a newly queued work item or from deleting participants - therefore led to an item being handed out to two callers at once.
      The search and the removal now happen within a single write lock, and only items that were really removed are returned
    * The work items of the re-index list are restored as "in progress" upon startup.
      The respective list is in memory only, so a re-index entry did not prevent a new work item for the same participant from being queued in parallel after a restart, and the re-index list could end up with several entries for the same participant
* The re-index job is scheduled as the last action of `PDIndexerManager.startIndexing ()`, so that it cannot start working on a partially restored state

v0.18.0 - 2026-09-07
* The public documentation pages of the publisher were updated to the current state of the implementation
    * The "Export data" page documents the participant identifier exports (`/export/participants-xml`, `/export/participants-json` and `/export/participants-csv`), the per IP and per file rate limiting of the downloads and that the download URLs respond with an HTTP redirect to the storage location
    * The "How to use it" page no longer declares the REST API and the data download as "work in progress"
    * The "REST API documentation" page describes that an invalid or too short search term is ignored instead of leading to an HTTP status code 400, that every request parameter may occur more than once, and uses current Peppol document type identifiers in all examples
* The "export all" job now really starts at 02:00 a.m. UTC, as it is documented, instead of at 02:00 a.m. in the time zone of the server
* A search no longer queries the search index twice.
  `IPDIndex.searchAll (...)` returns the total number of matching documents, that every search engine determines as a side effect of the search itself, instead of `void`.
  The separate `getCount (...)` call that the search UI and the REST search API used to fill in the total result count is therefore gone
    * `PDStorageManager.searchAll (...)` and `PDStorageManager.searchAllDocuments (...)` return the total hit count as well
    * The new method `PDStorageManager.search (...)` returns the new record `PDSearchResult`, that contains the matching business entities as well as the total hit count.
      `PDStorageManager.getAllDocuments (...)` is unchanged and is now a shortcut for it
    * Because both numbers now originate from the same query, the displayed total result count can no longer belong to a different state of the index than the returned entries
    * **Incompatible change**: implementations of `IPDIndex` must change the return type of `searchAll (...)`.
      Callers that are not interested in the total hit count can ignore the return value and don't need to be changed
* The OpenSearch implementation enables the exact total hit count tracking for searches with a maximum result count, because OpenSearch only counts up to `index.max_result_window` (10.000 by default) hits otherwise
* The export endpoints answer `HTTP HEAD` requests with the metadata of the currently published export file, so that a consumer can find out whether a new export exists, without spending one of its few daily download slots
    * The response uses HTTP status code 200 and contains the `ETag` and the `Last-Modified` of the stored file, its size in the new header `X-Export-Content-Length` and its content type in the new header `X-Export-Content-Type`.
      It deliberately does not issue the redirect that `GET` issues, because a signed redirect would be equally usable for a download and would therefore create an unmetered download path
    * See the new class `ExportMetadataHttpHandler` that replaces the default `HEAD` handler of `ExportServlet`
    * Because a `HEAD` request transfers no content, it has its own, far more generous rate limit per IP and per file, that is configurable via the new property `export.limit.headrequestsperday` (default 100) - see the new method `ExportRateLimit.isOverHeadLimit (...)`
    * The metadata read from S3 is cached in memory for the duration of the new property `export.metadata.cache` (default 5 minutes, duration grammar), so that only the first `HEAD` request per file and interval causes an S3 round trip - see the new method `S3Helper.headS3Object (...)`
* The `Cache-Control` header of the export redirects is `no-store` instead of `max-age=86400`, if the signing of the export URLs is enabled.
  The redirect then carries a short lived signature, so caching it would hand out a URL that is rejected as soon as the signature expired
* The "Export data" documentation page describes the `HEAD` requests, and that the redirect itself must not be cached and must not be reused, whereas the downloaded data may still be cached for up to 24 hours
* A search for a country code now also finds the entries that use a synonymous country code, because a Business Card may use a country code that differs from the ISO 3166-1 alpha-2 code of the respective code list.
  See [issue #15](https://github.com/phax/phoss-directory/issues/15) - thx @clancger
    * "GB" and "UK" are treated as synonyms of each other, as are "GR" and "EL" (the EU VAT prefix of Greece).
      Searching for any of them returns the entries of all the codes of the group
    * `PDQueryManager.getCountryCodeQuery (...)` therefore creates a query that matches any of the synonymous country codes, instead of a single exact match.
      It is unchanged for every country code that has no synonyms
    * This applies to the REST API search parameter `country` as well as to the country selector of the search page
* The background image of the public search page is a JPEG instead of a PNG - `imgs/peppol/peppol.jpg` (66 KB) replaces `imgs/peppol/peppol.png` (941 KB), reducing the largest asset of the search page by 93%
    * The image is a photo, for which the PNG format is inappropriate.
      It is stored as a progressive JPEG without metadata, so a browser can already display it while it is still being transferred
    * The dimensions are unchanged (2180x520 pixels), so the image stays sharp on high resolution displays.
      The CSS class `big-query-image` fills the Bootstrap container, that is at most 1320 pixels wide, using `background-size: cover`

v0.17.3 - 2026-09-05
* The interval after which the shadow event list is written to disk in total is configurable via the new property `indexer.shadowing.checkpoint`.
  It defaults to 5 minutes and uses the duration grammar (e.g. `30s`, `5m`, `1h 30m`), so `PDServerConfiguration.getIndexerShadowingCheckpointDuration ()` returns a `Duration`
    * Previously each checkpoint rewrote the complete file every 10 seconds, which is heavily disproportionate to the amount of data that actually changed if the queue is large.
      The write-ahead log keeps the events durable in between
* The interval of the shadow event dispatcher uses the duration grammar as well and is therefore configured via the new property `indexer.shadowing.interval` (e.g. `1m`) instead of `indexer.shadowing.interval.seconds`.
  The new method `PDServerConfiguration.getIndexerShadowingIntervalDuration ()` returns a `Duration` and replaces `getIndexerShadowingIntervalSeconds ()`
    * The deprecated property `indexer.shadowing.interval.seconds` is still evaluated, if the new one is not present, and logs a warning once.
      It will be removed in a future version
* The search results of the name search and of the generic search are now ordered by relevance (see [issue #49](https://github.com/phax/phoss-directory/issues/49))
    * An entry in which a word is exactly the search term is ranked highest, followed by the entries in which a word starts with the search term, followed by the entries that merely contain the search term inside a word
    * `PDQueryManager.getNameQuery (...)` therefore uses the previous "contains" query as a mandatory clause that does not contribute to the score, and adds a term query and a prefix query per search term as optional clauses that only influence the ordering
    * The new method `PDQueryManager.getGenericQuery (...)` does the same for the generic search field `q`.
      Additionally a match in the name of a business entity is ranked higher than a match in any other field
    * The search fields that perform an exact match (participant ID, country, identifier scheme, identifier value, registration date and document type ID) are combined as filters, so that they only limit the result set but no longer influence the ordering.
      See the new method `EPDSearchField.getCombinationOccurrence ()`.
      If a query consists of such search fields only, all clauses are combined as before, so that the ordering of these queries is unchanged
    * The set of matching entries is not affected by any of these changes - a mandatory clause selects the same documents no matter if it contributes to the score, and the added optional clauses can never add or remove a match.
      Both properties are asserted by the conformance test suite
    * `IPDIndex.searchAll (...)` must now return the documents ordered by descending relevance, if a positive maximum result count is provided.
      Both the Apache Lucene and the AWS OpenSearch implementation already did that
* The DataTables of the pages "Index Queue", "Re-Index List" and "Dead Index List" use server side pagination, so that only the rows of the currently displayed page are rendered
    * Previously every one of these tables was rendered as a whole and the result was kept in the session, which means the memory consumption was proportional to the number of entries times the number of logged in users
    * Paging, sorting and searching are performed on the work items themselves.
      The new enums `EIndexerWorkItemColumn` and `EReIndexWorkItemColumn` tie each shown column to the respective comparator and to the value the global search is performed on
    * The date and the number columns are sortable but no longer searchable, because the global search would have to match the localized text shown in the respective cell
* The search page offers a country selector next to the query field, that limits the results to a single country.
  The default selection is "All countries", meaning that no country filter is applied at all
    * The selectable countries are the countries of all the country specific Peppol participant identifier schemes - see the new class `HCPeppolCountrySelect` that is based on `PeppolParticipantCountryHelper.getAllSchemeCountryCodes ()`
    * The selected country is passed in the request parameter `country` - the same name the REST API search uses - and is applied on the country code of the business entity.
      Being an exact match, it is combined as a filter and therefore does not influence the relevance ordering of the results
* The job that exports all data creates audit items for its start, for both of its intermediate steps and for its end - the audit actions are `export-all-start`, `export-all-participant-ids`, `export-all-formats` and `export-all-end` (see the constants in `ExportAllDataJob`)
    * Every one of these audit items carries the overall duration of the job up to that point, so that the audit trail alone shows how long the export took.
      The two intermediate items carry the duration of their respective step as well
    * A step that failed is audited as a failure, including the names of the export formats that could not be created or uploaded
* The bulk import and the bulk delete of participants create an audit item when they start and when they end - `index-import-start`/`index-import-end` and `index-delete-start`/`index-delete-end`, built from the job type via the new method `AbstractPDParticipantFileJob.getAuditAction (...)`
    * Both items carry the ID of the user that triggered the job - the job runs in a worker thread, so the audit item itself is not bound to that user - plus the name of the uploaded file and the overall duration
    * The "end" item is audited as a failure if the job failed.
      If the job could not even be started, the "start" item is audited as a failure by the upload page
    * `AbstractPDParticipantFileJob.createLongRunningJobResult ()` is final now and merely wraps the new abstract method `createParticipantJobResult ()`, so that the outcome of the job is known when the "end" audit item is created
* The DataTables of the page "Participant list" uses server side pagination as well - exactly like the pages "Index Queue", "Re-Index List" and "Dead Index List" do
    * The new class `ContainedParticipant` is the row type, and the new enum `EContainedParticipantColumn` ties each shown column to the respective comparator and to the value the global search is performed on.
      The participant ID is sortable and searchable, the entity count is sortable only
    * The parameters `showall` and `maxentries` as well as the limit of 500 rendered participants were removed - every participant is reachable via paging now
    * The heading with the number of participants was removed, because the DataTables shows the total number of entries anyway, and determining it needs a full query of the search index
    * Note that every paging, sorting and searching operation queries all participants from the search index anew - the same query the previous rendering of the whole page performed once

v0.17.2 - 2026-09-04
* Added the page "Bulk delete participants" to delete participants from the search index from an uploaded file
    * The entries are deleted without verifying the owner, exactly like on the "Manually delete participant" page, so that entries owned by an SMP can be removed as well
    * All pending indexer work items of the deleted participants are withdrawn as well, because an already queued create/update work item would otherwise put the participant right back into the index
    * Added `PDIndexerManager.removeWorkItems (...)` that removes all work items of a set of participants from the work queue, the re-index list and the dead list
* Renamed the page "Import participants" to "Bulk import participants".
  Its menu item ID is unchanged, so existing bookmarks keep working
* Both bulk pages show a toolbar that links to the "Long running jobs" page, if that page is visible to the logged in user
* The "Bulk import participants" page no longer performs the import in the HTTP thread, so that importing tens of thousands of participants does not block the browser anymore
    * The uploaded file is stored below the data path and the new long running job `PDIndexImportJob` reads it and queues the participants in the background.
      The outcome is shown on the "Long running jobs" page
    * Only a single import may run at a time, and the page indicates whether one is currently running
    * The result no longer lists every single participant, but the number of queued, duplicate, already queued and syntactically invalid participant IDs, plus the first 100 entries of the problematic ones
    * Duplicate participant IDs within the import file are now detected and reported separately from those that already are in the indexing queue
* Both participant file pages accept the same two file formats, and the format is detected from the content of the file
    * XML - every element called `participant` with the attributes `scheme` and `value`, no matter where in the document it appears.
      That covers the participant list export as well as the full Business Card export
    * Text - one URI encoded participant ID per line (e.g. `iso6523-actorid-upis::9915:test`).
      Lines are trimmed, empty lines and lines starting with `#` are ignored
* Added `PDIndexerManager.queueWorkItems (...)` to queue many participants at once.
  Queueing n participants scanned the re-index list and the dead list n times each and wrote one log line per participant, which made bulk imports unusable.
  Both lists are now scanned exactly once per bulk call
* Added the button "Re-index all entries now" to the "Dead Index List" page, to move all dead entries back into the indexing queue.
  See [#89](https://github.com/phax/phoss-directory/issues/89)
    * Each entry is queued with its original action type, so that the respective entry is also removed from the dead list
* Fixed that on startup the persisted indexer work items were read and executed before the Business Card provider was set, so that all of them failed with "No BusinessCard Provider is present." and were moved to the re-index list.
  See [#90](https://github.com/phax/phoss-directory/issues/90)
    * The `PDIndexerManager` constructor no longer starts any indexing activity - the new method `PDIndexerManager.startIndexing ()` schedules the re-index job and reads the persisted work items, and it must be called after the Business Card provider was set
    * `startIndexing ()` throws an `IllegalStateException` if no Business Card provider is present, so that a wrong startup order cannot happen unnoticed
* The export of all Business Cards and participants queries the search index only once per participant instead of once per participant and export format, reducing the number of index queries of a full export run by 75%.
  See [#88](https://github.com/phax/phoss-directory/issues/88)
    * All the export formats are now created in a single pass over the participants, so that each participant is read, parsed and converted to `PDStoredBusinessEntity` objects only once
    * **Backwards incompatible change**: the `ExportAllManager.writeFile*` methods were replaced by `ExportAllManager.exportAll (...)` that takes the export formats to be created
    * Added the interface `IExportAllHandler` and the base class `AbstractExportAllHandler` - one implementation per export format, all fed with the data of every participant
    * Fixed that an export format that failed to be created was nevertheless uploaded to S3, overwriting the previously good file with a truncated one.
      Now only successfully created files are uploaded
    * The export status shown in the administration UI now contains the export progress and the name of the export format that is currently uploaded

v0.17.1 - 2026-08-31
* Fixed a concurrency issue in the Apache Lucene search index that could return the Business Card of an unrelated participant, if the index was modified while a search was running (security advisory [GHSA-8qhv-6p5x-2437](https://github.com/phax/phoss-directory/security/advisories/GHSA-8qhv-6p5x-2437))
    * The internal Lucene document IDs of a search result are only valid for the index reader that created them, but they were resolved via an independently obtained index reader that may have been reopened in the meantime
    * `PDLucene` now uses a Lucene `SearcherManager`, so that all the documents of a search result are resolved with exactly the searcher that was used for searching, and so that an index reader that is in use is neither replaced nor closed underneath the caller
    * This also fixes that the previously used `DirectoryReader` was never closed when the index changed
    * **Backwards incompatible change**: `PDLucene.getDirectoryReader ()`, `PDLucene.getSearcher ()` and `PDLucene.getDocument (int)` were replaced by `PDLucene.acquireSearcher ()` and `PDLucene.releaseSearcher (IndexSearcher)` - the previous API could not be used in a thread-safe way
    * **Backwards incompatible change**: the interface `ILuceneDocumentProvider` was removed and the constructor of `AllDocumentsCollector` takes the document consumer only - the documents are now resolved from the leaf reader that is currently being searched
    * The `phoss-directory-indexer-opensearch` implementation was not affected
    * Added the test `PDLuceneIndexConcurrentSearchFuncTest` that searches in parallel to index modifications and verifies that every result belongs to the queried participant

v0.17.0 - 2026-08-30
* The modules that only ever run inside the Directory server itself are now compiled for Java 25: `phoss-directory-indexer`, `phoss-directory-indexer-lucene`, `phoss-directory-indexer-opensearch`, `phoss-directory-indexer-conformance` and `phoss-directory-publisher`
    * `phoss-directory-client` and `phoss-directory-searchapi` are still compiled for Java 17, so that SMP servers running on Java 17 can keep using them
    * Building the project therefore requires Java 25 - the new POM property `java.version.server` holds the version of the server side modules
* **Backwards incompatible change**: `IPDIndexQuery` is now a `sealed` interface that only permits the contained implementations, and `PDIndexQueryBool`, `PDIndexQueryContains`, `PDIndexQueryPrefix` and `PDIndexQueryTerm` are now `final`.
  The set of queries was documented as being closed since v0.16.0 - it is now enforced by the compiler
    * As a result `PDLuceneIndex` and `PDOpenSearchIndex` translate the queries with an exhaustive `switch` instead of a chain of `instanceof` checks, so that adding a new query type is a compile error in every implementation of `IPDIndex` instead of a runtime error in the one that was forgotten
    * The same applies to `EPDIndexQueryOccur` - adding a new occurrence is now a compile error in both implementations
* The indexer work items are now handled by virtual threads instead of a fixed pool of 4 platform threads
    * Added the new configuration property `indexer.maxparallel` to configure the number of work items that are handled in parallel.
      It defaults to `4`, so the load that the Directory puts on the SMPs of the network is unchanged unless the property is raised deliberately
    * **Backwards incompatible change**: the constructor of `IndexerWorkItemQueue` takes the number of parallel work items as the second parameter
    * Added `IndexerWorkItemQueue.getMaxParallel ()`
    * Added `PDServerConfiguration.getIndexerMaxParallel ()` and the constant `PDServerConfiguration.DEFAULT_INDEXER_MAX_PARALLEL`
    * Note: virtual threads are always daemon threads, whereas the previous indexer threads were not.
      `PDIndexerManager.close ()` stops the queue explicitly on shutdown, so the remaining work items are still persisted
    * The administration navbar shows the configured parallelism next to the index queue length
* `PDIndexExecutor` translates `EIndexerWorkItemType` with an exhaustive `switch` expression, so that adding a new work item type is a compile error
* Fixed that "Download results as XML" on the public search page ignored the maximum result count of the search (default 50, see the `max` query parameter) and exported all matching Business Cards instead
    * **Backwards incompatible change**: `ExportAllManager.queryAllContainedBusinessCardsAsXML` takes the maximum result count as the second parameter
    * **Backwards incompatible change**: `PDSessionSingleton.setLastQuery` takes the maximum result count as the second parameter
    * Added `PDSessionSingleton.getLastQueryMaxResultCount ()`
* Note: when running on Java 25, Apache Lucene 8.11.4 logs a warning that `sun.misc.Unsafe::invokeCleaner` is terminally deprecated, because that is how `MMapDirectory` unmaps index files.
  This is harmless today but the method will be removed in a future JRE - the OpenSearch based search index is not affected

v0.16.0 - 2026-08-19
* The publisher web UI was switched from Bootstrap 4 to Bootstrap 5, using `ph-oton-bootstrap5` instead of `ph-oton-bootstrap4`
    * No functional change - this is a pure UI framework update
* All search index access is now performed via the new search engine independent interface `IPDIndex` (package `com.helger.pd.indexer.searchindex`), so that a different search engine can be plugged in later
    * Added the search engine independent document model `PDIndexDocument` / `PDIndexField` replacing the usage of the Lucene `Document` and `Field` classes
    * Added the search engine independent query model `IPDIndexQuery` (package `com.helger.pd.indexer.searchindex.query`) replacing the usage of the Lucene `Query` and `Term` classes
    * Added `PDLuceneIndex` as the single implementation of `IPDIndex`, that continues to use Apache Lucene as before - all Lucene usage is now limited to the package `com.helger.pd.indexer.lucene`
    * Each `IPDIndexQuery` caches the search engine specific query created from it, so that executing the same query object twice (as the UI and the REST API do, to get the results and the total hit count) does not translate it twice - creating the Lucene `WildcardQuery` objects of a generic search costs roughly 0.5 milliseconds
    * The `PDQueryManager` methods `getXYZLuceneQuery` were renamed to `getXYZQuery` and return `IPDIndexQuery` instead of the Lucene `Query`
    * The `PDStringField` methods `getExactMatchTerm` and `getContainsTerm` were replaced by `getExactMatchQuery`, `getPrefixQuery` and `getContainsQuery`
    * `PDMetaManager.getLucene ()` was replaced by `PDMetaManager.getIndex ()`
    * `PDStorageManager.searchAtomic (Query, Collector)` was removed, because it was Lucene specific - use `searchAll` instead
    * No functional change - the index content and all search results stay the same
* The search index implementation is now pluggable and is selected via the new configuration property `searchindex.type` - see [docs/opensearch.md](docs/opensearch.md)
    * Each implementation registers itself via the new SPI interface `IPDIndexProviderSPI` and is resolved by the new class `PDIndexFactory`
    * **Backwards incompatible change**: the Apache Lucene implementation was moved from `phoss-directory-indexer` to the new submodule `phoss-directory-indexer-lucene` (`searchindex.type=lucene`, still the default).
      The module `phoss-directory-indexer` contains no search index implementation anymore, so exactly one implementation submodule must be added to the classpath.
      `phoss-directory-publisher` depends on `phoss-directory-indexer-lucene`, so the default deployment is unchanged
* Added the new submodule `phoss-directory-indexer-opensearch` containing `PDOpenSearchIndex`, an implementation of `IPDIndex` for AWS OpenSearch (`searchindex.type=opensearch`)
    * The OpenSearch endpoint is configured via the new properties starting with `opensearch.`
    * Supported authentication types are AWS Signature Version 4 (for managed AWS OpenSearch Service domains) and no authentication (for local testing) - HTTP basic authentication is not supported
    * Unlike Apache Lucene, OpenSearch cannot delete and add documents atomically, and it does not guarantee the order in which the business entities of a participant are returned
* Added the new submodule `phoss-directory-indexer-conformance` containing the search engine independent conformance test suite that every implementation of `IPDIndex` must pass
    * `AbstractPDIndexConformanceTest` asserts the `IPDIndex` contract, `AbstractPDStorageManagerConformanceTest` asserts `PDStorageManager` on top of it
    * The previous `PDStorageManagerTest` and `PDLuceneIndexTest` were folded into these classes, so the very same assertions now run against Apache Lucene and AWS OpenSearch
    * The OpenSearch conformance tests skip themselves if no OpenSearch is reachable at `http://localhost:9200`

v0.15.7 - 2026-08-05
* Updated to parent-pom 3.1.0, enabling Reproducible Builds
* Updated to ph-commons 12.3.3
    * Updated to BouncyCastle 1.85, fixing a myriad of CVEs
    * JSON writing now escapes all control characters (`U+0000`-`U+001F`) as `\u00XX` per RFC 8259 - relevant for the JSON export
    * External XML resource resolution no longer resolves remote URL schemes by default, to prevent Server Side Request Forgery (SSRF)
    * The internal soft maps used for caching are now thread-safe - previously concurrent reads could corrupt them and let cache eviction hang while holding the cache write lock
* Updated to ph-web 11.4.3
    * Incoming requests are now wrapped in a `SafeHttpServletRequest`, avoiding "The request object has been recycled" errors e.g. from the long running request monitor
    * The HTTP proxy configuration is now activated by the presence of `http.proxy.host` and `http.proxy.port` alone; `http.proxy.enabled` only acts as an explicit kill-switch when set to `false`
* Updated to ph-oton 10.3.0 and ph-oton-bootstrap4 10.2.0
    * Added throttling on login, if unknown user names are used
    * Updated to Jetty 12.1.10
* Updated to peppol-commons 12.6.1
    * Updated to Peppol eDEC Code Lists v9.7
    * The SMP client now verifies that the participant and document type identifiers contained in the SMP response match the requested ones, so SMPs that resolve identifiers case insensitively are detected during indexing
    * Removed the EC SML fallback in `EPeppolNetwork`
    * `peppol-smp-client` no longer requires a JAX-WS (Metro) runtime
* Updated to peppol-ui 0.9.19
* `PDClient` now logs the absolute URL of each invoked indexer request

v0.15.6 - 2026-05-18
* Improved the verbosity and high-load handling of the internal scheduler - hoping we're capturing the underlying issue

v0.15.5 - 2026-05-18
* Added indexer shadowing support to replicate successful indexing requests to a downstream service (e.g. for PD2 migration).
  See the "Indexer Shadowing Configuration" section above for details
* Added `Cache-Control: max-age=86400` header on all `/export/*` redirect responses to improve cacheability
* Added per-IP per-file rate limiting on export redirects (sliding 24h window, configurable via `export.limit.requestsperday`, default 3 requests)
* Enabled S3 multipart uploads in `S3Helper`
* Removed OSGI bundling from `phoss-directory-client`, `phoss-directory-indexer` and `phoss-directory-searchapi`

v0.15.4 - 2026-03-17
* REST API returns errors as valid `application/json` or `application/xml` and no longer as `text/plain`
* Added new configuration property `peppol.lookup.enabled`
* Added link to Peppol Lookup service if the search term is a participant ID (if enabled)
* Added link to lookup service also in the "Support" menu

v0.15.3 - 2026-02-13
* Showing the errors found during indexation on the UI for better support

v0.15.2 - 2026-01-23
* S3 buckets get a max-age of 6 hours to improve cachability
* The check for Peppol Participant Identifier Value syntax was improved to follow the rules from the Peppol Policy for use of Identifiers 4.4.0

v0.15.1 - 2026-01-19
* Requires at least Java 17 again - my bad
* Updated changelog
* Trying to get `Content-Disposition` to work

v0.15.0 - 2026-01-18
* Requires at least Java 21
* Instead of streaming the export files to local disk, they are now stream to S3
* Instead of reading the files from local disk, they are redirected to S3

v0.14.10 - 2025-12-30
* Updated to Peppol eDEC Code Lists v9.5
* Added new configuration propery `webapp.api.allow.origin` to configure `Access-Control-Allow-Origin` response header
* Removed support for the `pd.properties` and `private-pd.properties` configuration sources
* The indexation happens now in 4 parallel threads
* The participant details are now showing the Participant Identifier Scheme name instead of the agency providing it
* The search result list details (like Name and Country) are now consistently aligned between the different participants
* Added a small hint for invalid Belgian CBE numbers in the Participant Details
* Fixed an error in the `directory-export-v3.xsd`
* Implemented an initial version of the change log.
  See [#76](https://github.com/phax/phoss-directory/issues/76)
* Showing the current queue length in the title bar to more easily evaluate possible delays

v0.14.9 - 2025-11-16
* Updated to ph-commons 12.1.0
* Using JSpecify annotations

v0.14.8 - 2025-11-13
* Fixed an error, that document types were not correctly extracted, if the SMP response contains a percent encoded participant identifier (fixed in peppol-smp-client 12.1.2)
* Trying to disable DNSJava caches.
  See [#77](https://github.com/phax/phoss-directory/issues/77)

v0.14.7 - 2025-11-04
* Created an updated XML Schema v3 for the XML export
* Using stream based JSON and XML export to reduce memory usage during export

v0.14.6 - 2025-11-03
* Improved "Export all" handling so that the participant list is queried only once
* Also removed any locking on export, to avoid blocking access to the export data while exporting

v0.14.5 - 2025-11-03
* Fixed a potential `NullPointerException` if a participant identifier could not be parsed
* Internal ownership representation was changed to not use the serial number anymore, therefore deletion should also work after a certificate update

v0.14.4 - 2025-11-03
* Fixed resilience when loading stored values that are invalid identifiers - was blocking the export

v0.14.3 - 2025-11-02
* Updated to eDEC Code Lists v9.4
* In case of an HTTP 429 response, the `Retry-After` header is set to the seconds to wait
* Removed unwanted "Peppol " in front of some predefined document type names
* Improved internal error and progress handling for export all job
* Made sure the HTTP 429 response is properly documented on the REST API documentation page

v0.14.2 - 2025-10-07
* Fixed HTTP response charset of CSV exports

v0.14.1 - 2025-10-03
* The export job is now scheduled to happen on 2am - more deterministically
* Added support for Peppol G2 + G3 support in parallel
* Removed the contact page form, as it was not working anymore
* Removed public page login
* Updated to eDEC Code Lists v9.3
* Fixed links to peppol.org and updated spelling where necessary

v0.14.0 - 2025-08-27
* Requires Java 17 as the minimum version
* Updated to ph-commons 12.0.0
* Removed all deprecated methods marked for removal

v0.13.6 - 2025-05-14
* Updated dependencies
* The version of the exported files have changed, because the code list states were incorporated (XML: v2 -> v3; JSON: v1 -> v2)

v0.13.5 - 2024-08-22
* Added a CORS HTTP response header for the REST API.
  See [#68](https://github.com/phax/phoss-directory/issues/68)

v0.13.4 - 2024-07-30
* Updated to peppol-commons 9.5.0 with eDEC Code Lists v8.9

v0.13.3 - 2024-05-24
* Updated to peppol-commons 9.4.0

v0.13.2 - 2024-04-02
* Ensured Java 21 compatibility

v0.13.1 - 2024-03-22
* Fixed the `name` REST API query parameter

v0.13.0 - 2023-11-13
* Removed submodule `phoss-directory-businesscard` and using `peppol-directory-businesscard` from https://github.com/phax/peppol-commons instead
* Updated code lists to v8.7

v0.12.3 - 2023-10-27
* Fixed the name of the attribute for the client certificate retrieval (`jakarta.`)
* Added special handling for Peppol Wildcard identifiers on the UI

v0.12.2 - 2023-08-24
* Updated to ph-oton 9.2.0
* Updated code lists to v8.6

v0.12.1 - 2023-08-16
* Introducing class `PDResultListMarshaller` in favour of `PDSearchAPI(Reader|Validator|Writer)`
* Added a BusinessCard JSON export

v0.12.0 - 2023-02-25
* Using Java 11 as the baseline
* Using **Servlet API 5.0.0** as the baseline: **JakartaEE 9, Java 11+, Apache Tomcat v10.0.x, Jetty 11.x**
* Updated to Jersey 3.1.1
* Updated to ph-commons 11
* Updated the known names to eDEC Code List v8.3

v0.11.1 - 2025-10-01
* Add the Disclaimer on the website
* Update the known document type and process IDs to eDEC codelist v9.3
* Added rudimentary support for Wildcard identifiers
* Fixed a bug in the name search
* Removed the Twitter links
* Added a BusinessCard JSON export
* The export of data is constantly scheduled to 2am instead of startup time
* Added a CORS HTTP response header for the REST API.
  See [#68](https://github.com/phax/phoss-directory/issues/68)

v0.11.0 - 2022-12-19
* Updated to Lucene 8.x

v0.10.5 - 2022-11-25
* Improved logging of indexation
* SMP client configuration became more resilient

v0.10.4 - 2022-11-14
* Added new configuration parameter `smp.tls.trust-all` to disable the TLS certificate checks for the SMP client

v0.10.3 - 2022-08-17
* Updated to Apache Http Client v5.x
* Updated to ph-web 9.7.1
* Fixed an error in the REST API with the "name" parameter when multilingual names are used

v0.10.2 - 2022-03-28
* Removed the code for the handling of objects marked as deleted
* Improved the owner check upon deletion

v0.10.1 - 2022-03-09
* Added export of participant IDs with metadata

v0.10.0 - 2022-03-06
* Only the SP owning a Participant can delete it.
  That implies, that upon certificate change the simple deletion will not work.
  It is recommended to first index the participant, so that the new certificate is used, and than delete it with the new certificate.
* Added an Admin page to manually delete a participant without an owner check
* Showing metadata information on participant details, if the admin user is logged in
* Removed the "SMP implementations" page
* Added a possibility to hide or customize the "Contact us" page
* Changed the PD Client configuration properties, to start with `pdclient.` and align the HTTP properties with SMP client configuration
    * `keystore.type` is now `pdclient.keystore.type`
    * `keystore.path` is now `pdclient.keystore.path`
    * `keystore.password` is now `pdclient.keystore.password`
    * `keystore.key.alias` is now `pdclient.keystore.key.alias`
    * `keystore.key.password` is now `pdclient.keystore.key.password`
    * `truststore.type` is now `pdclient.truststore.type`
    * `truststore.path` is now `pdclient.truststore.path`
    * `truststore.password` is now `pdclient.truststore.password`
    * `http.proxyHost` is now `http.proxy.host`
    * `http.proxyPort` is now `http.proxy.port`
    * `proxy.username` is now `http.proxy.username`
    * `proxy.password` is now `http.proxy.password`
    * `connect.timeout.ms` is now `http.connect.timeout.ms`
    * `request.timeout.ms` is now `http.request.timeout.ms`
    * `https.proxyHost` is no longer supported
    * `https.proxyPort` is no longer supported
* Fixed the default search background image URL

v0.9.10 - 2022-02-24
* Prepare for internal cleanup to get rid of the legacy "deleted" flag

v0.9.9 - 2021-12-21
* Updated to Log4J 2.17.0 because of CVE-2021-45105 - see https://logging.apache.org/log4j/2.x/security.html

v0.9.8 - 2021-12-14
* Updated to Log4J 2.16.0 because of CVE-2021-45046 - see https://www.lunasec.io/docs/blog/log4j-zero-day/

v0.9.7 - 2021-12-10
* Updated to Log4J 2.15.0 because of CVE-2021-44228 - see https://www.lunasec.io/docs/blog/log4j-zero-day/

v0.9.6 - 2021-11-02
* Improved support for JSON API in Business Card

v0.9.5 - 2021-03-22
* Updated to ph-commons 10
* Updated to peppol-commons 8.4.0
* Improved web UI customizability

v0.9.4 - 2021-02-01
* Fixed initialization order issue

v0.9.3 - 2021-02-01
* Updated to ph-commons 9.5.4
* Updated to ph-dns 9.5.2
* Updated to Jersey 2.32
* Reduced lock contention

v0.9.2 - 2020-09-24
* Increased customizability

v0.9.1 - 2020-09-18
* Updated to Jakarta JAXB 2.3.3

v0.9.0 - 2020-09-16
* Updated to ph-commons 9.4.8
* Changed the way how the configuration system works

v0.8.8 - 2020-08-30
* Updated to ph-commons 9.4.7
* Updated to ph-oton 8.2.6
* Updated to peppol-commons 8.1.7
* Using Java 8 date and time classes for JAXB created classes

v0.8.7 - 2020-05-27
* Updated to ph-commons 9.4.4
* Updated to new Maven groupIds
* Improved logging
* Improved resilience on identifier handling for stored entries

v0.8.6 - 2020-02-19
* URL decoding participant identifiers on indexation
* Updated to ph-commons 9.4.0

v0.8.5 - 2020-02-16
* Finalized PEPPOL -> Peppol change
* Added registration date to the export data (see [issue #45](https://github.com/phax/phoss-directory/issues/45))
* Updated to peppol-commons 8.x
* Removed support for old PKI v2
* Made the identifier factory customizable to avoid duplicate entries
* Improved the internal Admin interface a bit
* Added possibility to automatically purge unwanted duplicate entries
* Updated the underlying UI libraries
* The lists of known document type IDs and process ID were updated
* Details about document types are now part of the export (see [issue #46](https://github.com/phax/phoss-directory/issues/46))
* Added the possibility to export search result as XML (see [issue #43](https://github.com/phax/phoss-directory/issues/43))
* Enforcing the `PDClient` proxy configuration to be part of `PDHttpClientSettings`
* Improved internal error resilience
* Fixed a validation that broken the daily export because of invalid PD data
* Updated to ph-web 9.1.9
* Changed the internal `PDClient` HTTP configuration API to use `HttpClientSettings` (backwards incompatible change) 
* The `PDClient` now checks for the key alias in a case insensitive manner (improved resilience) 

v0.8.4 - 2020-01-24
* Updated to Jersey 2.30
* The Directory client has no more default truststore path and password
* The Directory client configuration can now be read from the path denoted by the environment variable `DIRECTORY_CLIENT_CONFIG`
* Updated the static texts changing `PEPPOL` to `Peppol`

v0.8.3 - 2020-01-08
* Added logo in the left top (using configuration property `webapp.applogo.image.path`)
* Setting `Content-Length` HTTP header for the downloads
* Made FavIcons customizable
* Added rate limit for search API (using configuration property `rest.limit.requestspersecond`)

v0.8.2 - 2019-10-14
* Added support to download all Business Cards as CSV
* Added support to download all Business Cards as XML but without the document types (see [issue #42](https://github.com/phax/phoss-directory/issues/42))
* Class `PDBusinessCard` got a default JSON representation
* Updated to Jersey 2.29.1
* Added support to download all Participant IDs only as XML, JSON and CSV

v0.8.1 - 2019-07-29
* Updated to Jersey 2.29
* `PDClientConfiguration` can now be re-initialized during runtime
* Known document type identifiers and process identifiers can now be used (see [issue #13](https://github.com/phax/phoss-directory/issues/13))
* Extended XML export to include the new document types (see [issue #41](https://github.com/phax/phoss-directory/issues/41))
* Added page to see the current Index Queue

v0.8.0 - 2019-06-27
* Renamed project `peppol-directory` to `phoss-directory`
* **Maven artifact IDs changed** from `peppol-directory*` to `phoss-directory*`
* Updated to `peppol-commons` 7.0.0
* Downgraded to Lucene 7.7.2
* Fixed an issue with `total-result-count` and paging in the REST API (see [issue #39](https://github.com/phax/phoss-directory/issues/39))
* Updated to Apache httpclient 4.5.9
* Updated to ph-oton 8.2.0
* Added a new internal page for importing identifiers
* The internal format for exporting participant IDs was updated to be used in the import

v0.7.2 - 2019-05-13
* Added new submodule `peppol-directory-searchapi` with basic elements for using the query API and the response documents
* Updated default truststore of `peppol-directory-client`
* Updated to Lucene 8.1.0

v0.7.1 - 2019-03-17
* Added new method `PDBusinessCardHelper.parseBusinessCard`
* Updated to Lucene 8.0.0

v0.7.0 - 2018-12-02
* Added a link on the UI to download all business cards as XML
* Fixed the build timestamp property
* Fixed error when showing ReIndex entries of non-existing participants when using `ESensUrlProvider`
* Added the XML Schema for the API search results
* Added the XML Schema for the export data
* Added a page explaining the export data
* Requires ph-commons 9.2.0
* Updated UI to use Bootstrap 4.1

v0.6.2 - 2018-10-17
* If more hits are present than visible, it is displayed on the UI
* Made the available SML information objects customizable
* Removed the configuration item `sml.id` - either fixed SMP or all configured SMLs are queried upon indexing
* Updated to Apache Lucene 7.5
* Multilingual business entities are now supported via a new Business Card XML Schema - for Belgium
* The query API response document layout for XML was changed.
  `name` has now multiplicity 1..n instead of 1..1.
* The query API response document layout for JSON was changed.
  `name` is now an array instead of a `string`.
* Multiple parallel queries on the PD are possible.

v0.6.1 - 2018-06-04
* Avoid potential exception on invalid input parameters
* Updated to Jersey 2.27
* Updated to Apache Lucene 7.3
* Improved handling of multiple search parameters in name, geoinfo and additionalInfo
* Updated to peppol-commons 6.1.0
* Updated to ph-commons 9.1.0
* Introduced an internal "generic business card representation"
* An initial "export all business cards" was created

v0.6.0 - 2018-03-06
* Updated to ph-commons 9.0.1
* Updated to Apache Lucene 7.2.1
* Fixed some issues (as #30)
* Requires peppol-commons 6.0.1 for new OpenPEPPOL PKI v3
* Added support for trusting an arbitrary number of client certificate issuers (for the server only)
* Added support for configuring more than two truststores in pd.properties (for the server only)
* Added support for usage in the TOOP4EU project
* User interface texts can be changed from "PEPPOL Directory" to something else
* The PD client configuration now includes connection and request timeout, as well as proxy credentials

v0.5.1 - 2017-07-21
* Extended `PDClient` to explicitly support a configurable truststore.
  A default truststore for the current setup is included.
* PD client https hostname verification can now be 
* PD client has now a custom exception callback to catch exceptions in the operations and handle them outside the client.
* Removed the JDK 6 PD client because the ECC certificates used are only supported by JDK 7 onwards.
  The old version is anyway in the Maven central repository.

v0.5.0 - 2017-07-12
* Updated release for `https://directory.peppol.eu` and `https://test-directory.peppol.eu`

---

My personal [Coding Styleguide](https://github.com/phax/meta/blob/master/CodingStyleguide.md) |
It is appreciated if you star the GitHub project if you like it.
