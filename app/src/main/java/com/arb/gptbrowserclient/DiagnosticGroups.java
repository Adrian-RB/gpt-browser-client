package com.arb.gptbrowserclient;

import java.util.*;

/** Read-only presentation grouping, never merge or discard persisted occurrences. */
final class DiagnosticGroups {
    static List<List<DiagnosticReport>> group(List<DiagnosticReport> reports){
        Map<List<String>,List<DiagnosticReport>> groups=new LinkedHashMap<>();
        for(DiagnosticReport report:reports){
            List<String> key=Arrays.asList(report.event.kind.code,report.revision,report.version,report.variant,report.engine);
            groups.computeIfAbsent(key,ignored->new ArrayList<>()).add(report);
        }
        return new ArrayList<>(groups.values());
    }
    private DiagnosticGroups(){}
}
