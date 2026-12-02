package com.arb.gptbrowserclient;

import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

/** One exact selected report, success only after platform callback returns. */
final class DiagnosticActions {
    static void copy(String text,Consumer<String> clipboard){
        if(text==null||text.getBytes(StandardCharsets.UTF_8).length>500000)throw new IllegalStateException("Large report");
        clipboard.accept(text);
    }
}
