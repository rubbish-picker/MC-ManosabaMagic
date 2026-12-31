package com.rubbishpicker.manosabamagic.common.utils;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import java.awt.FileDialog;
import java.awt.Frame;
import java.awt.GraphicsEnvironment;
import java.awt.Toolkit;
import java.awt.EventQueue;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.JFileChooser;
import javax.swing.filechooser.FileNameExtensionFilter;

import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

public final class LocalImagePicker {
    private LocalImagePicker() {
    }

    public static Optional<File> pickImageFile() {
        List<File> files = pickImageFiles(false);
        if (files.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(files.getFirst());
    }

    public static List<File> pickImageFiles(boolean allowMultiple) {
        boolean headless = GraphicsEnvironment.isHeadless();
        if (headless) {
            ManosabaMagic.LOGGER.warn("LocalImagePicker running in headless mode: will try tinyfd only");
        }
        ManosabaMagic.LOGGER.debug("LocalImagePicker start: allowMultiple={}", allowMultiple);

        AtomicReference<List<File>> resultRef = new AtomicReference<>(List.of());
        Runnable chooserTask = () -> resultRef.set(openChooser(allowMultiple, headless));
        if (headless) {
            chooserTask.run();
        } else if (EventQueue.isDispatchThread()) {
            chooserTask.run();
        } else {
            try {
                EventQueue.invokeAndWait(chooserTask);
            } catch (Exception ignored) {
                ManosabaMagic.LOGGER.warn("LocalImagePicker failed to invoke chooser on EDT", ignored);
                return List.of();
            }
        }
        ManosabaMagic.LOGGER.debug("LocalImagePicker done: selectedCount={}", resultRef.get().size());
        return resultRef.get();
    }

    private static List<File> openChooser(boolean allowMultiple, boolean headless) {
        List<File> tinyFdFiles = openTinyFdChooser(allowMultiple);
        if (!tinyFdFiles.isEmpty()) {
            ManosabaMagic.LOGGER.debug("LocalImagePicker backend=tinyfd selectedCount={}", tinyFdFiles.size());
            return tinyFdFiles;
        }
        if (headless) {
            ManosabaMagic.LOGGER.warn("LocalImagePicker headless: tinyfd returned empty");
            return List.of();
        }
        ManosabaMagic.LOGGER.debug("LocalImagePicker backend=tinyfd returned empty, fallback to swing");
        List<File> files = openSwingChooser(allowMultiple);
        if (!files.isEmpty()) {
            ManosabaMagic.LOGGER.debug("LocalImagePicker backend=swing selectedCount={}", files.size());
            return files;
        }
        ManosabaMagic.LOGGER.debug("LocalImagePicker backend=swing returned empty, fallback to awt");
        return openAwtDialog(allowMultiple);
    }

    private static List<File> openTinyFdChooser(boolean allowMultiple) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer patterns = stack.mallocPointer(1);
            patterns.put(stack.UTF8("*.png;*.jpg;*.jpeg;*.webp"));
            patterns.flip();

            String selected = TinyFileDialogs.tinyfd_openFileDialog(
                    "Select Image",
                    "",
                    patterns,
                    "Image files",
                    allowMultiple);
            if (selected == null || selected.isBlank()) {
                return List.of();
            }
            return parseTinyFdSelection(selected, allowMultiple);
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.debug("LocalImagePicker tinyfd backend failed", t);
            return List.of();
        }
    }

    private static List<File> parseTinyFdSelection(String raw, boolean allowMultiple) {
        if (!allowMultiple) {
            File f = new File(raw);
            if (f.isFile()) {
                return List.of(f);
            }
            return List.of();
        }

        String[] parts = raw.split("\\|");
        if (parts.length <= 1) {
            File f = new File(raw);
            if (f.isFile()) {
                return List.of(f);
            }
            return List.of();
        }

        File base = new File(parts[0]);
        List<File> out = new ArrayList<>();
        for (int i = 1; i < parts.length; i++) {
            if (parts[i] == null || parts[i].isBlank()) {
                continue;
            }
            File f = new File(base, parts[i]);
            if (f.isFile()) {
                out.add(f);
            }
        }
        return out;
    }

    private static List<File> openSwingChooser(boolean allowMultiple) {
        try {
            JFileChooser chooser = new JFileChooser();
            chooser.setDialogTitle("Select Image");
            chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
            chooser.setMultiSelectionEnabled(allowMultiple);
            chooser.setAcceptAllFileFilterUsed(false);
            chooser.setFileFilter(new FileNameExtensionFilter("Images (*.png, *.jpg, *.jpeg, *.webp)", "png", "jpg",
                    "jpeg", "webp"));

            int result = chooser.showOpenDialog(null);
            if (result != JFileChooser.APPROVE_OPTION) {
                return List.of();
            }

            if (allowMultiple) {
                File[] selected = chooser.getSelectedFiles();
                if (selected == null || selected.length == 0) {
                    return List.of();
                }
                List<File> out = new ArrayList<>(selected.length);
                for (File f : selected) {
                    if (f != null && f.isFile()) {
                        out.add(f);
                    }
                }
                return out;
            }

            File selected = chooser.getSelectedFile();
            if (selected == null || !selected.isFile()) {
                return List.of();
            }
            return List.of(selected);
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.debug("LocalImagePicker swing backend failed", t);
            return List.of();
        }
    }

    private static List<File> openAwtDialog(boolean allowMultiple) {
        try {
            final FileDialog dialog = new FileDialog((Frame) null, "Select Image", FileDialog.LOAD);
            dialog.setMultipleMode(allowMultiple);
            dialog.setFilenameFilter((dir, name) -> {
                String lower = name.toLowerCase(Locale.ROOT);
                return lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg")
                        || lower.endsWith(".webp");
            });

            dialog.setVisible(true);

            if (allowMultiple) {
                File[] selected = dialog.getFiles();
                if (selected == null || selected.length == 0) {
                    return List.of();
                }
                List<File> out = new ArrayList<>(selected.length);
                for (File f : selected) {
                    if (f != null && f.isFile()) {
                        out.add(f);
                    }
                }
                ManosabaMagic.LOGGER.debug("LocalImagePicker backend=awt selectedCount={}", out.size());
                return out;
            }

            String fileName = dialog.getFile();
            String directory = dialog.getDirectory();
            if (fileName == null || directory == null) {
                return List.of();
            }
            File file = new File(directory, fileName);
            if (!file.isFile()) {
                return List.of();
            }
            ManosabaMagic.LOGGER.debug("LocalImagePicker backend=awt selected={}", file.getAbsolutePath());
            return List.of(file);
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.debug("LocalImagePicker awt backend failed", t);
            return List.of();
        }
    }

    public static Optional<File> fileFromClipboardIfImageFilePathPresent() {
        if (GraphicsEnvironment.isHeadless()) {
            return Optional.empty();
        }

        try {
            Transferable contents = Toolkit.getDefaultToolkit().getSystemClipboard().getContents(null);
            if (contents == null) {
                return Optional.empty();
            }
            if (contents.isDataFlavorSupported(DataFlavor.stringFlavor)) {
                String text = (String) contents.getTransferData(DataFlavor.stringFlavor);
                if (text == null || text.isBlank()) {
                    return Optional.empty();
                }
                File file = new File(text.trim());
                if (file.isFile()) {
                    return Optional.of(file);
                }
            }
        } catch (UnsupportedFlavorException | IOException ignored) {
        }

        return Optional.empty();
    }
}
