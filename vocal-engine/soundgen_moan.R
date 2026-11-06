args <- commandArgs(trailingOnly = TRUE)
if (length(args) != 2) stop("Expected a vocalization kind and output path.")
kind <- tolower(args[[1]])
output_path <- normalizePath(args[[2]], mustWork = FALSE)
allowed <- c("moan", "laugh", "kiss", "sigh", "gasp")
if (!(kind %in% allowed)) stop("Unsupported vocalization kind.")
dir.create(dirname(output_path), recursive = TRUE, showWarnings = FALSE)
setwd(dirname(output_path))
suppressPackageStartupMessages(library(soundgen))
set.seed(sample.int(.Machine$integer.max, 1))

# SoundGen creates a generic non-linguistic source. The private Seed-VC stage
# applies Capri's speaker identity to voiced sounds; kiss-like effects stay SFX.
if (kind == "moan") {
  soundgen(
    nSyl = 2, sylLen = c(520, 680), pauseLen = 140,
    pitch = list(time = c(0, 0.28, 0.72, 1), value = c(205, 285, 245, 175)),
    formants = "a", creakyBreathy = 0.45, temperature = 0.18,
    jitterDep = 0.2, shimmerDep = 0.15, play = FALSE, saveAudio = TRUE
  )
} else if (kind == "laugh") {
  soundgen(
    nSyl = 5, sylLen = c(115, 195), pauseLen = c(55, 105),
    pitch = list(time = c(0, 0.22, 0.55, 0.82, 1), value = c(255, 325, 275, 340, 250)),
    formants = "a", creakyBreathy = 0.12, temperature = 0.16,
    jitterDep = 0.35, shimmerDep = 0.22, play = FALSE, saveAudio = TRUE
  )
} else if (kind == "sigh") {
  soundgen(
    nSyl = 1, sylLen = 760,
    pitch = list(time = c(0, 0.18, 0.72, 1), value = c(190, 160, 105, 75)),
    formants = "u", creakyBreathy = 0.9, temperature = 0.12,
    play = FALSE, saveAudio = TRUE
  )
} else if (kind == "gasp") {
  soundgen(
    nSyl = 1, sylLen = 185,
    pitch = list(time = c(0, 0.2, 0.65, 1), value = c(220, 390, 330, 250)),
    formants = "a", creakyBreathy = 0.08, temperature = 0.2,
    attackLen = c(4, 85), jitterDep = 0.12, play = FALSE, saveAudio = TRUE
  )
} else if (kind == "kiss") {
  # A short unvoiced, breath-and-pop style effect; not speech or a voice clone.
  soundgen(
    nSyl = 1, sylLen = 135, pitch = c(NA, NA),
    formants = NULL, mouth = c(0, 0.8, 0.1),
    noise = list(time = c(0, 0.18, 0.48, 1), value = c(-65, -8, -24, -70)),
    temperature = 0.12, play = FALSE, saveAudio = TRUE
  )
}

generated <- file.path(getwd(), "soundgen.wav")
if (!file.exists(generated)) stop("soundgen did not create soundgen.wav")
if (file.info(generated)$size < 1000) stop("Generated source audio is unexpectedly small")
if (!file.copy(generated, output_path, overwrite = TRUE)) stop("Could not move generated audio")
