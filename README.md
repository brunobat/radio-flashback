# ruc-memory

Catalogues the hourly broadcast recordings of Radio Universidade de Coimbra. For every file named
`yyyyMMddHHmmss.wav` in a folder tree, it:

1. transcribes the hour with a local Whisper service (speech is mostly European Portuguese);
2. splits the hour into programs and station breaks (publicity, hour markers, jingles) with a local LLM;
3. describes each program on its own: name, author, guests, sound technician, category, music genre, headlines,
   summary, and whether what the host says about the date or time contradicts the file name;
4. joins programs that run across consecutive hour files, and writes three CSV files.

Each stage is saved to disk before the next one starts, so an interrupted or failed run continues where it stopped.
Files are processed strictly one at a time, in file-name time order.

Built with Quarkus 4.0.0.CR1, LangChain4j (Ollama) and Java 21.

## Quick start

With Whisper and Ollama already running (the full setup of both is under [Prerequisites](#prerequisites)):

```shell
# 1. Both answer, and each has its model
curl http://localhost:9000/v1/models       # Whisper: lists Systran/faster-whisper-large-v3
curl http://localhost:11434/api/tags       # Ollama: lists qwen2.5:14b

# 2. Build
./mvnw package -DskipTests

# 3. Process the archive; the CSVs are written to ./ruc-output/csv
java -Druc.stt.model=Systran/faster-whisper-large-v3 \
    -jar target/quarkus-app/quarkus-run.jar ingest --input /archive/ruc --output ./ruc-output
```

`--input` is a folder, never a single file, and only files named `yyyyMMddHHmmss.wav` in it are processed. An MP3
recording is accepted when its name ends in `.wav`; the content is detected. To try one file, put it alone in a
folder under such a name.

If a service is on another address, add `-Druc.stt.url=http://localhost:<port>` for Whisper or
`-Dquarkus.langchain4j.ollama.base-url=http://localhost:<port>` for Ollama in step 3. A missing model is fetched
with `curl -X POST http://localhost:9000/v1/models/Systran/faster-whisper-large-v3` or `ollama pull qwen2.5:14b`.

## Bootstrapping the project

The project was created with the Quarkus CLI for 4.0.0.CR1:

```shell
quarkus create app com.brunobat:ruc-memory \
    --platform-bom=io.quarkus.platform:quarkus-bom:4.0.0.CR1 \
    --java=21 --no-code \
    --extension=rest-jackson,rest-client-jackson,picocli,quarkus-langchain4j-ollama,arc
```

Without the CLI, the Maven plugin does the same:

```shell
mvn io.quarkus.platform:quarkus-maven-plugin:4.0.0.CR1:create \
    -DprojectGroupId=com.brunobat -DprojectArtifactId=ruc-memory \
    -DplatformGroupId=io.quarkus.platform -DplatformArtifactId=quarkus-bom -DplatformVersion=4.0.0.CR1 \
    -DjavaVersion=21 -DnoCode \
    -Dextensions=rest-jackson,rest-client-jackson,picocli,quarkus-langchain4j-ollama,arc
```

The Maven form was run against this project: it selects exactly the five extensions in `pom.xml` and imports
`quarkus-langchain4j-bom` next to `quarkus-bom`. Two test dependencies are added by hand afterwards:
`io.quarkus:quarkus-junit-mockito` and `io.rest-assured:rest-assured`.

## Prerequisites

- Java 21. Maven comes with the wrapper (`./mvnw`).
- A Whisper HTTP service and Ollama, both running locally, for real runs. The test suite needs neither.

### Speech-to-text: a local Whisper service

Transcription goes through the `SpeechToTextService` interface:

```java
package com.brunobat.rucmemory.transcription.service;

public interface SpeechToTextService {
    Transcript transcribe(Path audioFile, AudioFormat format) throws TranscriptionException;
}
// Transcript(String language, List<TranscriptPiece> pieces)
// TranscriptPiece(double startSecond, double endSecond, String text)
```

The default implementation, `WhisperSpeechToTextService`, uploads the file as multipart to the OpenAI-compatible
`POST {ruc.stt.url}/v1/audio/transcriptions`, with `response_format=verbose_json`,
`timestamp_granularities[]=segment`, the language hint (`ruc.stt.language`, default `pt`) and, when set, the model
name (`ruc.stt.model`). The upload is named `.mp3` or `.wav` after the format detected from the file content, so MP3
data saved under a `.wav` name is decoded correctly. Two servers expose this endpoint.

#### speaches (formerly faster-whisper-server)

1. Start the container. It listens on port 8000 inside; publish it on 9000, the default of `ruc.stt.url`. The volume
   keeps downloaded models across container restarts.

   ```shell
   # CPU
   docker run -d --name whisper -p 9000:8000 \
       -v hf-hub-cache:/home/ubuntu/.cache/huggingface/hub ghcr.io/speaches-ai/speaches:latest-cpu
   # NVIDIA GPU (needs the NVIDIA container toolkit)
   docker run -d --name whisper --gpus all -p 9000:8000 \
       -v hf-hub-cache:/home/ubuntu/.cache/huggingface/hub ghcr.io/speaches-ai/speaches:latest-cuda
   ```

2. Wait until it answers:

   ```shell
   curl http://localhost:9000/health        # OK
   ```

3. Download a model. The server starts with none and does not download one on its own; a transcription request for
   a model that is not installed is answered with `404`.

   ```shell
   curl -X POST http://localhost:9000/v1/models/Systran/faster-whisper-large-v3
   curl http://localhost:9000/v1/models     # lists the installed models
   ```

4. Give ruc-memory the same model name. This server rejects a request without a model (`422`), so `ruc.stt.model` is
   required with it. Uncomment the line in `application.properties` and rebuild, or pass it at start:

   ```shell
   java -Druc.stt.model=Systran/faster-whisper-large-v3 -jar target/quarkus-app/quarkus-run.jar serve
   ```

5. Optional: check the server on its own with any WAV or MP3 before running ruc-memory:

   ```shell
   curl http://localhost:9000/v1/audio/transcriptions \
       -F file=@/archive/ruc/2004/03/16/20040316230000.wav \
       -F model=Systran/faster-whisper-large-v3 -F language=pt -F response_format=verbose_json
   ```

   The answer is JSON with a `segments` list, each with `start`, `end` and `text`.

#### A Whisper container that is already running

Nothing has to be restarted; ruc-memory only needs its address and a model it has installed.

1. Find the port it is published on: `docker ps --format '{{.Names}}\t{{.Image}}\t{{.Ports}}'`. For
   `0.0.0.0:8000->8000/tcp` the base URL is `http://localhost:8000`.
2. Check that it serves the OpenAI-compatible path, with the request of step 5 above against that port. A `404` on
   the path itself means the image offers another API (some Whisper images only have `/asr`) and cannot be used
   as it is; run one of the two servers of this section instead, or write an adapter as described below.
3. For speaches, list the installed models with `curl http://localhost:<port>/v1/models` and download one if the
   list is empty (step 3 above).
4. Start ruc-memory with that address and model:

   ```shell
   java -Druc.stt.url=http://localhost:8000 -Druc.stt.model=Systran/faster-whisper-large-v3 \
       -jar target/quarkus-app/quarkus-run.jar serve
   ```

#### whisper.cpp server

Built from <https://github.com/ggml-org/whisper.cpp>, serving the same path:

```shell
./build/bin/whisper-server -m models/ggml-large-v3.bin --host 127.0.0.1 --port 9000 \
    --inference-path /v1/audio/transcriptions
```

It loads one model at start-up and ignores `ruc.stt.model`.

Which model to use:

- `large-v3` gives the best Portuguese transcription. On a GPU it transcribes an hour in a few minutes.
- `medium` is the practical choice on a CPU, where `large-v3` can take longer than the hour of audio itself;
  `medium` is several times faster at a modest cost in accuracy.
- Raise `ruc.stt.timeout` (default 30 minutes per file) on slow machines.

What was verified: the request and response format are tested against an HTTP stub
(`WhisperSpeechToTextServiceTest`). The speaches steps above were also run with the packaged application against
`ghcr.io/speaches-ai/speaches:latest-cpu` and the `Systran/faster-whisper-tiny` model on a ten-second English
sample, which produced a correct `transcript.json`. Portuguese quality, a full hour and the whisper.cpp server were
not tried, so do one real hour first (see [Manual verification](#manual-verification)).

**Using another speech-to-text engine.** Write a CDI bean that implements `SpeechToTextService` and mark it as the
selected alternative; nothing else changes:

```java
@Alternative
@Priority(1)
@ApplicationScoped
public class MyEngineSpeechToTextService implements SpeechToTextService {
    @Override
    public Transcript transcribe(Path audioFile, AudioFormat format) throws TranscriptionException {
        // call the engine; return the pieces with their offsets in seconds from the start of the file
    }
}
```

The end-to-end test does exactly this with `FakeSpeechToTextService`, enabled through a test profile.

### LLM: Ollama

Ollama uses port 11434. First check whether one is already running there, which is the case after a native install
(the installer registers a service that starts with the machine):

```shell
curl http://localhost:11434/api/version
```

**If it answers**, use that one and do not start a container; a second Ollama on the same port fails with
`Bind for 0.0.0.0:11434 failed: port is already allocated` or `address already in use`. Only pull the model:

```shell
ollama pull qwen2.5:14b
```

**If nothing answers**, start the container:

```shell
# CPU, or add --gpus all for an NVIDIA GPU
docker run -d --name ollama -p 11434:11434 -v ollama:/root/.ollama ollama/ollama
docker exec ollama ollama pull qwen2.5:14b
```

**To run the container next to an existing Ollama**, publish it on another host port and tell ruc-memory:

```shell
docker run -d --name ollama -p 11435:11434 -v ollama:/root/.ollama ollama/ollama
docker exec ollama ollama pull qwen2.5:14b
java -Dquarkus.langchain4j.ollama.base-url=http://localhost:11435 -jar target/quarkus-app/quarkus-run.jar serve
```

To see what holds a port: `docker ps --filter publish=11434` for containers, `sudo ss -ltnp | grep 11434` for
other processes. A native Ollama is stopped with `sudo systemctl stop ollama`.

The model is set by `quarkus.langchain4j.ollama.chat-model.model-id` (default `qwen2.5:14b`). The segmentation agent
reads the whole hour in one request: about 9,000–10,000 Portuguese words plus time codes, around 25,000 tokens. The
context window is therefore set to 32,768 tokens:

```properties
quarkus.langchain4j.ollama.chat-model.model-options.num-ctx=32768
```

A model with a smaller window drops the end of the hour without any error, so choose one that supports at least
32k tokens (the Qwen 2.5 family does). A 14B model at that context size needs roughly 16 GB of GPU memory; on smaller
machines use `qwen2.5:7b`, which keeps the window but gives weaker segmentation and analysis. Requests time out after
`quarkus.langchain4j.ollama.timeout` (10 minutes).

## Building and testing

```shell
./mvnw verify
```

The tests replace speech-to-text and the LLM with mocks or fakes, so nothing needs to be running.

## Running

Package once, then use the two commands of the jar:

```shell
./mvnw package -DskipTests
java -jar target/quarkus-app/quarkus-run.jar --help
```

### `ingest`: batch run

```shell
java -jar target/quarkus-app/quarkus-run.jar ingest --input /archive/ruc --output ./ruc-output
```

`--input` and `--output` default to `ruc.input-root` and `ruc.output-root`. The command processes every file, then
regenerates the CSVs, and prints a summary such as:

```
processed: 3, already done: 120, skipped (invalid name): 2, skipped (other): 0, failed: 1
skipped: notes.txt (invalid name)
failed: 2004/03/17/20040317010000.wav (unsupported or unreadable audio)
exported: 412 rows to ruc-output/csv
```

Exit codes:

| Code | Meaning |
|---|---|
| `0` | No file failed |
| `1` | At least one file failed; it is retried by the next run, from its last completed stage |
| `2` | The run could not start: invalid arguments, a missing or unreadable input root, or another run holding the output root |

The batch command does not start the HTTP server.

### `serve`: REST API

```shell
java -jar target/quarkus-app/quarkus-run.jar serve
```

It listens on port 8080 (`quarkus.http.port`) and runs over the configured input and output roots.

The server takes the same settings as `ingest`, as `-D` options before `-jar`: `-Druc.input-root=/archive/ruc`
instead of `--input`, and `-Druc.stt.model=…` for the Whisper model.

The three ports and how to move each when it is taken:

| Service | Default | To change it |
|---|---|---|
| ruc-memory REST API | 8080 | `-Dquarkus.http.port=8081` |
| Whisper | 9000 | publish the container elsewhere (`-p 9001:8000`) and set `-Druc.stt.url=http://localhost:9001` |
| Ollama | 11434 | publish the container elsewhere (`-p 11435:11434`) and set `-Dquarkus.langchain4j.ollama.base-url=http://localhost:11435` |

| Request | Response |
|---|---|
| `POST /api/runs` | `202` with the run status (`runId`, `status: RUNNING`, …); `409` while another run, here or a batch `ingest`, holds the output root |
| `GET /api/runs/{runId}` | `200` with `status` (`RUNNING`, `COMPLETED`, `FAILED`), `currentFile`, the counts of the batch summary, `failed` files with reasons, and `exportedRows`; `404` for an unknown id |
| `GET /api/runs/latest` | The latest run, as above; `404` before the first run |
| `GET /api/export/programs.csv`, `guests.csv`, `headlines.csv` | `200 text/csv; charset=UTF-8` with the current file; `404` before the first export |

A run whose files partly fail still ends `COMPLETED`, with the failures listed. `FAILED` means the run could not run
at all, for example because `ruc.input-root` is not set. Run statuses are kept in memory, so they are lost on restart.

```shell
curl -X POST localhost:8080/api/runs
curl localhost:8080/api/runs/latest
curl -o programs.csv localhost:8080/api/export/programs.csv
```

### One run at a time

A run holds an operating-system lock on `<output>/.lock` while it works, so the batch command and the server never
process the same output root at the same time. The lock is released when the run ends, and also when the process
dies, so a run that was killed never blocks the next one.

## Configuration

Set in `src/main/resources/application.properties`, or override at start with `-Dkey=value` or environment
variables (for example `RUC_INPUT_ROOT`).

| Key | Default | Meaning |
|---|---|---|
| `ruc.input-root` | — | Folder tree with the broadcast files; required unless `--input` is given |
| `ruc.output-root` | `./ruc-output` | Where state, transcripts and CSVs go |
| `ruc.boundary-tolerance` | `PT5M` | How far two files may deviate from one hour apart and still count as consecutive |
| `ruc.llm.max-retries` | `2` | Extra attempts when the model fails or answers with something unusable |
| `ruc.stt.url` | `http://localhost:9000` | Base URL of the Whisper service |
| `ruc.stt.language` | `pt` | Language hint for transcription; empty means auto-detect |
| `ruc.stt.model` | — | Model name sent to the Whisper service; required by speaches, ignored by whisper.cpp |
| `ruc.stt.timeout` | `PT30M` | Maximum time to transcribe one file |
| `quarkus.langchain4j.ollama.base-url` | `http://localhost:11434` | Ollama |
| `quarkus.langchain4j.ollama.chat-model.model-id` | `qwen2.5:14b` | Model used by both agents |
| `quarkus.langchain4j.ollama.chat-model.model-options.num-ctx` | `32768` | Context window; see [Ollama](#llm-ollama) |
| `quarkus.langchain4j.ollama.timeout` | `PT10M` | Maximum time for one model request |

Times in file names are Europe/Lisbon local time, and all output times are Europe/Lisbon with their offset, for
example `2004-07-26T00:01:00+01:00`. In the repeated hour when summer time ends, a file-name time is read as the
first (summer-time) occurrence.

## What gets written

The output root mirrors the input tree, one folder per broadcast file:

```
ruc-output/
├── .lock
├── csv/
│   ├── programs.csv
│   ├── guests.csv
│   └── headlines.csv
└── files/
    └── 2004/03/16/20040316230000/
        ├── state.json        stage reached, status, last error, attempts
        ├── transcript.json   time-coded transcript, written before segmentation starts
        ├── segments.json     programs and station breaks with their offsets
        └── analysis.json     the fields of each segment, written after every segment
```

Stages go `PENDING → TRANSCRIBED → SEGMENTED → ANALYZED`. A file that fails keeps what it had finished, and the next
run continues from there; within analysis, segments already done are not sent to the model again. A file that reached
`ANALYZED` is never processed again. Files whose content is neither WAV nor MP3 fail at transcription; files whose
name is not `yyyyMMddHHmmss.wav` are skipped and reported.

The CSVs are rebuilt after every run from every analysed file under the output root. They are UTF-8 with a byte
order mark (so spreadsheet programs show accents), use `;` as separator and CRLF line endings, and quote a value only
when it contains `;`, `"` or a line break.

`programs.csv` has one row per program and one per station break, ordered by start time:

```
program_id;source_files;block_type;category;music_genre;program_name;author;sound_technician;start_time;end_time;summary;discrepancy;discrepancy_details
20040316230000-01;20040316230000.wav;STATION_BREAK;MISC;;;;;2004-03-16T23:00:00+00:00;2004-03-16T23:01:00+00:00;;false;
20040316230000-02;20040316230000.wav|20040317000000.wav;PROGRAM;MUSIC;rock;Rock em Stock;Ana Lopes;;2004-03-16T23:01:00+00:00;2004-03-17T00:30:00+00:00;;false;
20040317000000-03;20040317000000.wav;PROGRAM;NEWS;;Noticiário RUC;;;2004-03-17T00:31:00+00:00;2004-03-17T01:00:00+00:00;A greve na universidade continua. …;true;"O locutor diz 02:00; o ficheiro indica 00:31."
```

- `program_id` is the first file's name without extension plus the segment number in that file.
- `category` is one of `MUSIC`, `INTERVIEW`, `NEWS`, `SPORT`, `MISC`. `music_genre` is filled only for `MUSIC`, with
  `misc` when no genre dominates. `summary` (2–5 sentences) and the headlines exist only for `NEWS` and `INTERVIEW`.
- A program cut by the hour boundary appears once, listing every file in `source_files`. It is merged when the files
  are an hour apart (± `ruc.boundary-tolerance`), both parts are programs reaching the boundary, and the names match
  ignoring case and accents (or, without names, the author and category match).
- Unknown people stay empty. Text is written in the language spoken: Portuguese speech gives European Portuguese, and
  English artist and song names stay in English.

`guests.csv` has one row per guest, and `headlines.csv` one row per headline (up to 10) with its position:

```
program_id;guest
20040316230000-02;Pedro Gomes
20040316230000-02;Maria Reis

program_id;position;headline
20040317000000-03;1;Greve na universidade
20040317000000-03;2;Eleições académicas
```

## Manual verification

Output quality depends on the real models, which the tests cannot check. Before cataloguing the archive, run one
real hour end to end:

1. Start Whisper and Ollama as described above.
2. Put one recorded hour with talk in it (news or an interview is best) in an empty folder, then run
   `java -jar target/quarkus-app/quarkus-run.jar ingest --input <folder> --output /tmp/ruc-check`.
3. Check `files/…/transcript.json`: the text should be Portuguese and the last piece should end near 3600 seconds.
4. Check `files/…/segments.json`: the boundaries should fall where shows, jingles and publicity really change, and
   the last segment should reach the end of the hour. A plan that stops early points to a context window that is too
   small for the model.
5. Check `csv/programs.csv` and `csv/headlines.csv`:
   - headlines and summaries of Portuguese speech are in European Portuguese, not Brazilian Portuguese or English;
   - English artist and song names stay in English;
   - people appear only when they are named on air, one per row in `guests.csv`;
   - if the host mentions the time, `discrepancy` is `false` when it matches the file name and `true`, with both
     times in the details, when it does not.
6. Run the same command again: it should report `already done: 1` and make no calls to Whisper or Ollama.

The agents' system messages are in English (checked by `AgentPromptTest`); only the generated content follows the
spoken language.
