package com.rplbo.ukdw.todolistfix.agent;

import com.anthropic.core.JsonValue;
import com.anthropic.models.beta.messages.BetaTool;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Daftar semua tool yang boleh dipanggil agen, beserta tingkat risikonya. */
public final class ToolRegistry {

    private final Map<String, AgentTool> tools = new LinkedHashMap<>();

    public ToolRegistry register(AgentTool tool) {
        if (tools.containsKey(tool.name())) {
            throw new IllegalArgumentException("Tool ganda: " + tool.name());
        }
        tools.put(tool.name(), tool);
        return this;
    }

    public Optional<AgentTool> get(String name) {
        return Optional.ofNullable(tools.get(name));
    }

    public Collection<AgentTool> all() {
        return Collections.unmodifiableCollection(tools.values());
    }

    /**
     * Definisi tool untuk request Messages API. Label risiko ikut ditulis di deskripsi. Tool yang mengubah data atau
     * membuat dokumen memakai {@code strict}, jadi API menjamin inputnya sesuai skema.
     */
    public List<BetaTool> toApiTools() {
        List<BetaTool> list = new ArrayList<>();
        for (AgentTool t : tools.values()) {
            String desc = "[" + t.risk() + "] " + t.description()
                    + (t.risk().needsApproval() ? " Aksi ini TIDAK langsung dijalankan: masuk antrean persetujuan pengguna." : "");
            BetaTool.InputSchema.Builder schema = BetaTool.InputSchema.builder()
                    .properties(JsonValue.from(t.properties()))
                    .required(t.required());
            BetaTool.Builder tool = BetaTool.builder().name(t.name()).description(desc);
            if (t.risk().needsApproval()) {
                tool.strict(true);
                schema.putAdditionalProperty("additionalProperties", JsonValue.from(false));
            }
            list.add(tool.inputSchema(schema.build()).build());
        }
        return list;
    }
}
