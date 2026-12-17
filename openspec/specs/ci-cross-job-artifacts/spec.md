# ci-cross-job-artifacts Specification

## Purpose
TBD - created by archiving change replace-ci-cache-with-artifacts. Update Purpose after archive.
## Requirements
### Requirement: Run-scoped build outputs are shared between jobs via workflow artifacts

The build-test-deploy workflow SHALL use GitHub workflow artifacts (`actions/upload-artifact` / `actions/download-artifact`) to pass run-scoped intermediate build outputs between jobs of the same workflow run. It SHALL NOT use the GitHub Actions cache (`actions/cache/save` / `actions/cache/restore`) for these run-scoped outputs.

The run-scoped outputs in scope are:
- the Gradle build directory (`build`),
- the frontend artefacts (`src/main/app/node_modules`, `src/main/app/src/generated/types`),
- the built ZAC JAR (`target/zaakafhandelcomponent.jar`),
- the OpenAPI spec of ZAC (`build/generated/openapi/META-INF/openapi/openapi.json`),
- the integration test results of every shard (`build/test-results/itest/**/*.xml`).

#### Scenario: Producing job uploads outputs as artifacts

- **WHEN** the `build` job has built the ZAC JAR, the OpenAPI spec, the frontend artefacts and the Gradle outputs
- **THEN** each output is uploaded with `actions/upload-artifact` under a distinct artifact name
- **AND** the outputs are uploaded before the job runs the linters, the static analysis and the compilation of the tests
- **AND** no `actions/cache/save` step is used to store these outputs

#### Scenario: Consuming job downloads outputs as artifacts

- **WHEN** a downstream job (`frontend-unit-tests`, `itest-shard`, `e2e-tests`, or `build-docker-image-and-run-itests`) needs an output produced by an earlier job
- **THEN** it retrieves the output with `actions/download-artifact` using the matching artifact name
- **AND** no `actions/cache/restore` step is used to retrieve these outputs

#### Scenario: Consuming job starts together with the build job

- **WHEN** a test job (`frontend-unit-tests`, `itest-shard` or `e2e-tests`) needs an output of the `build` job, or an `itest-shard` job needs the settings of the ZAC image of the `determine-version` job
- **THEN** it starts together with that job and does its preparation, such as starting its kind stack, first
- **AND** it waits with `scripts/github/wait-for-artifact.sh` until that job has uploaded the output
- **AND** the script waits a few seconds more after the output is listed, so that `actions/download-artifact` also finds it by its ID
- **AND** it fails when that job completes without uploading the output
- **AND** the script sends every check of the artifact as a conditional request with the ETag of the previous answer, so that a check without a change gets 304 Not Modified and does not count against the REST API rate limit of the `GITHUB_TOKEN`
- **AND** the script fails at once with a message that names the rate limit when the REST API refuses a request because the rate limit is used up

#### Scenario: Backend unit tests compile the code themselves

- **WHEN** the `backend-unit-tests` job runs
- **THEN** it compiles the code itself and starts together with the `build` job, without outputs of the `build` job

#### Scenario: Frontend artefacts retain dotfiles and executable permissions

- **WHEN** the frontend artefacts (`node_modules` and the generated types) are passed from `build` to `frontend-unit-tests`
- **THEN** they are archived with `tar` before upload and extracted after download
- **AND** the downloaded tree retains hidden entries such as `node_modules/.bin` and the executable bit on its CLI shims, so the `npm` and `npmRun*` Gradle commands can run

#### Scenario: Integration test results passed to the aggregation job

- **WHEN** an `itest-shard` job has run its share of the integration tests
- **THEN** it uploads its JUnit XML test results as a workflow artifact named after the shard
- **AND** the `build-docker-image-and-run-itests` job downloads the artifacts of all shards and publishes them as one check

#### Scenario: Docker image passed to the push job through the registry

- **WHEN** the first `itest-shard` job has run its integration tests on `main` or a `hotfix/*` branch
- **THEN** it pushes the tested image to the container registry under its build number tag
- **AND** the `push-docker-image` job adds the release tags in the registry without downloading the image

### Requirement: Artifacts are uniquely scoped to a single workflow run

Each shared output SHALL be uniquely identified within its workflow run so that downstream jobs retrieve the artifact produced by the same run and never an output from an unrelated run.

#### Scenario: Download matches the producing run

- **WHEN** a downstream job downloads an artifact by name
- **THEN** it receives the artifact uploaded by the `build` (or `itest-shard`) job of the same workflow run

### Requirement: Genuine dependency caches are preserved

The change SHALL leave dependency-level caching mechanisms unchanged: the `setup-java` Maven cache, the `gradle/actions/setup-gradle` cache, and the Docker Buildx `type=gha` build cache.

#### Scenario: Dependency caching unaffected

- **WHEN** the workflow runs after the change
- **THEN** the `setup-java` Maven cache, the Gradle setup cache, and the Docker Buildx `type=gha` cache continue to operate as before

