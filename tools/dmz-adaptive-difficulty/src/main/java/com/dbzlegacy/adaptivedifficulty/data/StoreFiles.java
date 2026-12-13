package com.dbzlegacy.adaptivedifficulty.data;

import com.dbzlegacy.adaptivedifficulty.AdaptiveDifficultyMod;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 4.8.15: shared safety for LM's whole-file JSON stores (dojos, spars, rivals, rival progression,
 * character services, chamber wave cooldowns).
 *
 * <ul>
 *   <li>{@link #quarantine}: a file that cannot be read is renamed aside with a timestamp, never
 *       overwritten or deleted, and the path is logged loudly. The store then starts empty; its next
 *       save writes a fresh file and the damaged one stays next to it for recovery.</li>
 *   <li>When the damaged file cannot be moved aside, the store must refuse every save until a later
 *       load succeeds (the same rule {@link LmPlayerStore} uses for an unreadable player file).</li>
 *   <li>{@link #writeAtomic}: every save writes a temp file in the same directory and renames it over
 *       the target, so a crash mid-save leaves the previous file whole.</li>
 * </ul>
 */
public final class StoreFiles {
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private StoreFiles() {}

    /** Writes the body to a temp file next to it, then renames it over the target. */
    public interface Body {
        void write(Writer writer) throws IOException;
    }

    /**
     * Moves an unreadable store file aside as {@code <name>.corrupt-<yyyyMMdd-HHmmss>} (a counter is added if
     * that name is taken; nothing is ever replaced). Returns the new path, or {@code null} when the file could
     * not be moved, in which case the caller must not save over it this session.
     */
    public static Path quarantine(Path file, String label, Throwable cause) {
        String why = cause == null ? "unknown error" : cause.toString();
        if (file == null || !Files.exists(file)) {
            AdaptiveDifficultyMod.LOGGER.error("[{}] {} could not be read ({}), and the file is gone.",
                    AdaptiveDifficultyMod.MOD_ID, label, why);
            return null;
        }
        String base = file.getFileName() + ".corrupt-" + LocalDateTime.now().format(STAMP);
        Path target = file.resolveSibling(base);
        for (int i = 1; Files.exists(target) && i < 1000; i++) {
            target = file.resolveSibling(base + "-" + i);
        }
        try {
            Files.move(file, target); // no REPLACE_EXISTING: never overwrite another quarantined copy
        } catch (Throwable moveErr) {
            AdaptiveDifficultyMod.LOGGER.error(
                    "[{}] !!! {} could not be read ({}) and could not be moved aside ({}). It is left untouched"
                            + " at {} and will NOT be saved over this session. Fix or restore it, then restart.",
                    AdaptiveDifficultyMod.MOD_ID, label, why, moveErr.toString(), file.toAbsolutePath());
            return null;
        }
        AdaptiveDifficultyMod.LOGGER.error(
                "[{}] !!! {} could not be read ({}). The damaged file was kept as {} and {} starts empty."
                        + " To recover, stop the server, fix or restore that file to {}, and start again.",
                AdaptiveDifficultyMod.MOD_ID, label, why, target.toAbsolutePath(), label, file.toAbsolutePath());
        return target;
    }

    /**
     * Load/save state of one store. Stores parse into a fresh object first and only swap it in on success, so
     * a failed reload never wipes good data already in memory.
     *
     * <ul>
     *   <li>Failed first load (memory empty): the file is quarantined and the store starts empty, but it does not
     *       write that empty state (shutdown and periodic saves are skipped) until something actually changes.</li>
     *   <li>Failed reload (a good load is still in memory): memory is kept and written back on the next save.</li>
     *   <li>The damaged file could not be moved aside: no save at all until a later load succeeds.</li>
     * </ul>
     */
    public static final class Guard {
        private final String label;
        private boolean loadedOk;
        private boolean failedEmpty;
        private boolean readOnly;
        private boolean warnedRefusal;
        private String problem = "";
        private Path quarantined;

        public Guard(String label) {
            this.label = label;
        }

        /** A load succeeded (file read, or no file yet). */
        public synchronized void loaded() {
            loadedOk = true;
            failedEmpty = false;
            readOnly = false;
            warnedRefusal = false;
            problem = "";
            quarantined = null;
        }

        /**
         * A load failed: quarantine the file. Returns true when a good earlier load is still in memory and should be
         * marked dirty so it is written back over the (now moved) path.
         */
        public synchronized boolean failed(Path file, Throwable cause) {
            problem = cause == null ? "unknown error" : cause.toString();
            quarantined = quarantine(file, label, cause);
            readOnly = quarantined == null && file != null && Files.exists(file);
            warnedRefusal = false;
            if (loadedOk) {
                return !readOnly;
            }
            failedEmpty = true;
            return false;
        }

        /** Whether a save may write now; {@code dirty} is whether the store holds unsaved changes. */
        public synchronized boolean maySave(boolean dirty) {
            if (readOnly) {
                if (!warnedRefusal) {
                    warnedRefusal = true;
                    AdaptiveDifficultyMod.LOGGER.error(
                            "[{}] {} is not being saved: its damaged file could not be moved aside, so it is kept"
                                    + " as is. Changes this session are not stored.", AdaptiveDifficultyMod.MOD_ID, label);
                }
                return false;
            }
            return !(failedEmpty && !dirty);
        }

        /** A save wrote real data: the store is back to normal saving. */
        public synchronized void saved() {
            failedEmpty = false;
        }

        public synchronized boolean lastLoadFailed() {
            return failedEmpty || readOnly || !problem.isEmpty();
        }

        public synchronized boolean readOnly() {
            return readOnly;
        }

        public synchronized String problem() {
            return problem;
        }

        /** Where the damaged file was moved, or null. */
        public synchronized Path quarantined() {
            return quarantined;
        }
    }

    /** Throws when a parse produced nothing from a file that exists (empty or truncated to nothing). */
    public static <T> T requireParsed(T parsed, Path file) throws IOException {
        if (parsed == null) {
            throw new IOException("file " + file.getFileName() + " is empty or holds no data");
        }
        return parsed;
    }

    /** Temp file in the same directory, then an atomic rename over {@code file} (plain rename if unsupported). */
    public static void writeAtomic(Path file, Body body) throws IOException {
        Files.createDirectories(file.getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            try (Writer writer = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                body.write(writer);
            }
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomic) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException | RuntimeException e) {
            try {
                Files.deleteIfExists(tmp);
            } catch (Throwable ignored) {
            }
            throw e;
        }
    }
}
