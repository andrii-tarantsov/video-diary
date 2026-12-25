package dev.videodiary.server

import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.util.concurrent.TimeUnit

/** Extracts audio and a thumbnail with ffmpeg. The input is a file path or an HTTPS URL. */
class MediaTool(private val timeout: Duration = Duration.ofMinutes(10)) {

    fun hasAudio(input: String): Boolean = run(
        "ffprobe", "-v", "error", "-select_streams", "a", "-show_entries", "stream=index", "-of", "csv=p=0", input,
    ).isNotBlank()

    /** Mono, 16 kHz, 32 kbit/s: 10 minutes take about 2.4 MB, below the 25 MB limit of the transcription API. */
    fun extractAudio(input: String, target: Path) {
        run(
            "ffmpeg", "-v", "error", "-nostdin", "-y", "-i", input,
            "-vn", "-ac", "1", "-ar", "16000", "-c:a", "aac", "-b:a", "32k", target.toString(),
        )
    }

    fun extractThumbnail(input: String, target: Path, at: Duration) {
        run(
            "ffmpeg", "-v", "error", "-nostdin", "-y", "-ss", "%d.%03d".format(at.seconds, at.toMillisPart()),
            "-i", input, "-frames:v", "1", "-vf", "scale='min(640,iw)':-2", "-q:v", "4", target.toString(),
        )
        check(Files.exists(target) && Files.size(target) > 0) { "ffmpeg produced no thumbnail" }
    }

    private fun run(vararg command: String): String {
        val output = Files.createTempFile("media", ".out")
        val errors = Files.createTempFile("media", ".err")
        try {
            val process = ProcessBuilder(*command)
                .redirectOutput(output.toFile()).redirectError(errors.toFile()).start()
            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                process.destroyForcibly()
                error("${command[0]} did not finish in $timeout")
            }
            // The error text is not included: it can contain a signed URL.
            check(process.exitValue() == 0) { "${command[0]} failed with exit code ${process.exitValue()}" }
            return Files.readString(output)
        } finally {
            Files.deleteIfExists(output)
            Files.deleteIfExists(errors)
        }
    }
}
