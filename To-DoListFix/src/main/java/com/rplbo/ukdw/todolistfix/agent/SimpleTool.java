package com.rplbo.ukdw.todolistfix.agent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Implementasi AgentTool berbasis builder, supaya definisi tool ringkas. */
public final class SimpleTool implements AgentTool {

    @FunctionalInterface
    public interface Handler {
        String handle(ToolContext ctx, Map<String, Object> input) throws Exception;
    }

    @FunctionalInterface
    public interface Check {
        void check(ToolContext ctx, Map<String, Object> input) throws Exception;
    }

    private final String name;
    private final String description;
    private final RiskLevel risk;
    private final Map<String, Object> properties;
    private final List<String> required;
    private final Map<String, Object> userProperties;
    private final Predicate<Map<String, Object>> sends;
    private final Handler summarizer;
    private final Check readyCheck;
    private final Handler handler;
    private final Handler undoHandler;

    private SimpleTool(Builder b) {
        this.name = b.name;
        this.description = b.description;
        this.risk = b.risk;
        this.properties = Collections.unmodifiableMap(new LinkedHashMap<>(b.properties));
        this.required = List.copyOf(b.required);
        this.userProperties = Collections.unmodifiableMap(new LinkedHashMap<>(b.userProperties));
        this.sends = b.sends;
        this.summarizer = b.summarizer;
        this.readyCheck = b.readyCheck;
        this.handler = b.handler;
        this.undoHandler = b.undoHandler;
    }

    /**
     * Potongan skema dengan urutan tetap. Map.of() mengacak urutannya di setiap start aplikasi, padahal prompt cache
     * hanya terpakai bila definisi tool sama persis.
     */
    public static Map<String, Object> ordered(Object... keysAndValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) map.put((String) keysAndValues[i], keysAndValues[i + 1]);
        return Collections.unmodifiableMap(map);
    }

    public static Builder read(String name, String description) {
        return new Builder(name, description, RiskLevel.READ);
    }

    public static Builder write(String name, String description) {
        return new Builder(name, description, RiskLevel.WRITE);
    }

    public static Builder external(String name, String description) {
        return new Builder(name, description, RiskLevel.EXTERNAL);
    }

    @Override public String name() { return name; }
    @Override public String description() { return description; }
    @Override public RiskLevel risk() { return risk; }
    @Override public Map<String, Object> properties() { return properties; }
    @Override public List<String> required() { return required; }
    @Override public Map<String, Object> userProperties() { return userProperties; }
    @Override public boolean sends(Map<String, Object> input) { return sends.test(input); }

    @Override
    public String summarize(ToolContext ctx, Map<String, Object> input) throws Exception {
        return summarizer != null ? summarizer.handle(ctx, input) : name + " " + input;
    }

    @Override
    public void checkReady(ToolContext ctx, Map<String, Object> input) throws Exception {
        if (readyCheck != null) readyCheck.check(ctx, input);
    }

    @Override
    public String execute(ToolContext ctx, Map<String, Object> input) throws Exception {
        return handler.handle(ctx, input);
    }

    @Override
    public boolean undoable() {
        return undoHandler != null;
    }

    @Override
    public String undo(ToolContext ctx, Map<String, Object> undoData) throws Exception {
        if (undoHandler == null) return AgentTool.super.undo(ctx, undoData);
        return undoHandler.handle(ctx, undoData);
    }

    public static final class Builder {
        private final String name;
        private final String description;
        private final RiskLevel risk;
        private final Map<String, Object> properties = new LinkedHashMap<>();
        private final List<String> required = new ArrayList<>();
        private final Map<String, Object> userProperties = new LinkedHashMap<>();
        private Predicate<Map<String, Object>> sends = input -> false;
        private Handler summarizer;
        private Check readyCheck;
        private Handler handler;
        private Handler undoHandler;

        private Builder(String name, String description, RiskLevel risk) {
            this.name = name;
            this.description = description;
            this.risk = risk;
        }

        /** Properti sederhana: type = string / number / integer / boolean. */
        public Builder prop(String key, String type, String desc, boolean isRequired) {
            return schema(key, ordered("type", type, "description", desc), isRequired);
        }

        /** Lihat {@link AgentTool#userProperties}. */
        public Builder userProp(String key, String desc) {
            userProperties.put(key, ordered("type", "string", "description", desc));
            return this;
        }

        /** Lihat {@link AgentTool#sends}. */
        public Builder sends(Predicate<Map<String, Object>> sends) {
            this.sends = sends;
            return this;
        }

        /** Array berisi string. */
        public Builder stringArray(String key, String desc, boolean isRequired) {
            return schema(key, ordered("type", "array", "items", Map.of("type", "string"), "description", desc), isRequired);
        }

        public Builder schema(String key, Map<String, Object> schema, boolean isRequired) {
            properties.put(key, schema);
            if (isRequired) required.add(key);
            return this;
        }

        public Builder summary(Handler summarizer) {
            this.summarizer = summarizer;
            return this;
        }

        /** Lihat {@link AgentTool#checkReady}. */
        public Builder ready(Check readyCheck) {
            this.readyCheck = readyCheck;
            return this;
        }

        public Builder handler(Handler handler) {
            this.handler = handler;
            return this;
        }

        /** Cara membatalkan aksi; menerima data yang dicatat handler lewat ctx.recordUndo(). */
        public Builder undo(Handler undoHandler) {
            this.undoHandler = undoHandler;
            return this;
        }

        public SimpleTool build() {
            if (handler == null) throw new IllegalStateException("Tool " + name + " belum punya handler");
            return new SimpleTool(this);
        }
    }
}
