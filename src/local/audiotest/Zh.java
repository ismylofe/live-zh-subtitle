package local.audiotest;

import android.icu.text.Transliterator;
import android.util.Log;

import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;

import java.util.function.Consumer;

/** Traditional Chinese with ML Kit's on-device models (downloaded once). Main thread only. */
final class Zh {
    private final Translator translator;
    private final Consumer<String> output;
    private boolean ready, busy, closed;
    private String pending;

    /** output receives each translation, or null when translation is unavailable. */
    Zh(String language, Consumer<String> output) {
        this.output = output;
        translator = Translation.getClient(new TranslatorOptions.Builder()
                .setSourceLanguage(language.substring(0, 2))
                .setTargetLanguage(TranslateLanguage.CHINESE).build());
        translator.downloadModelIfNeeded()
                .addOnSuccessListener(done -> {
                    ready = true;
                    next();
                })
                .addOnFailureListener(e -> fail("model download failed", e));
    }

    /** Only the newest text waits while one translation is running. */
    void translate(String text) {
        pending = text;
        next();
    }

    private void next() {
        if (closed || busy || !ready || pending == null) return;
        String text = pending;
        pending = null;
        busy = true;
        translator.translate(text)
                .addOnSuccessListener(chinese -> {
                    busy = false;
                    if (closed) return;
                    // ML Kit only outputs Simplified Chinese.
                    output.accept(Transliterator.getInstance("Hans-Hant").transliterate(chinese));
                    next();
                })
                .addOnFailureListener(e -> {
                    busy = false;
                    fail("translate failed", e);
                });
    }

    private void fail(String what, Exception e) {
        Log.e("sub", what, e);
        if (!closed) output.accept(null);
    }

    void close() {
        closed = true;
        translator.close();
    }
}
