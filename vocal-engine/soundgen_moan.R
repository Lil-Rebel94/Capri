args <- commandArgs(trailingOnly = TRUE)
if (length(args) != 1) stop("Expected one output path.")
output_path <- normalizePath(args[[1]], mustWork = FALSE)
dir.create(dirname(output_path), recursive = TRUE, showWarnings = FALSE)
setwd(dirname(output_path))
suppressPackageStartupMessages(library(soundgen))
set.seed(sample.int(.Machine$integer.max, 1))
# Generic non-linguistic source only; the private voice-conversion stage applies Capri's timbre.
soundgen(
  nSyl = 2, sylLen = c(520, 680), pauseLen = 140,
  pitch = list(time = c(0, 0.28, 0.72, 1), value = c(205, 285, 245, 175)),
  formants = "a", creakyBreathy = 0.45, temperature = 0.18,
  jitterDep = 0.2, shimmerDep = 0.15, play = FALSE, saveAudio = TRUE
)
generated <- file.path(getwd(), "soundgen.wav")
if (!file.exists(generated)) stop("soundgen did not create soundgen.wav")
if (file.info(generated)$size < 1000) stop("Generated source audio is unexpectedly small")
if (!file.copy(generated, output_path, overwrite = TRUE)) stop("Could not move generated audio")
