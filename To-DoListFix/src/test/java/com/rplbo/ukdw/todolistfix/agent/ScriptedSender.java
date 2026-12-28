package com.rplbo.ukdw.todolistfix.agent;

import com.anthropic.core.ObjectMappers;
import com.anthropic.models.beta.messages.BetaMessage;
import com.anthropic.models.beta.messages.MessageCreateParams;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** Pengirim palsu: mengembalikan respons berurutan dan menyimpan request yang dikirim. */
public final class ScriptedSender implements AgentOrchestrator.MessageSender {
    final Deque<BetaMessage> replies = new ArrayDeque<>();
    final List<MessageCreateParams> requests = new ArrayList<>();

    public ScriptedSender reply(String stopReason, String contentJson) { return reply(stopReason, contentJson, "null"); }

    public ScriptedSender reply(String stopReason, String contentJson, String stopDetailsJson) {
        return reply(stopReason, contentJson, stopDetailsJson, "{\"input_tokens\":10,\"output_tokens\":10}");
    }

    ScriptedSender reply(String stopReason, String contentJson, String stopDetailsJson, String usageJson) {
        String json = "{\"id\":\"msg_" + replies.size() + "\",\"type\":\"message\",\"role\":\"assistant\","
                + "\"model\":\"claude-opus-5-5\",\"content\":" + contentJson + ",\"stop_reason\":\"" + stopReason
                + "\",\"stop_details\":" + stopDetailsJson + ",\"stop_sequence\":null,\"usage\":" + usageJson + "}";
        try {
            replies.add(ObjectMappers.jsonMapper().readValue(json, BetaMessage.class));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        return this;
    }

    @Override
    public BetaMessage send(MessageCreateParams params) {
        requests.add(params);
        return replies.removeFirst();
    }

    public static String toolUse(String id, String name, String inputJson) {
        return "{\"type\":\"tool_use\",\"id\":\"" + id + "\",\"name\":\"" + name + "\",\"input\":" + inputJson + "}";
    }

    static ScriptedSender kopiSenja() {
        return new ScriptedSender()
                .reply("tool_use", "[" + toolUse("t1", "extract_brief",
                        "{\"client_name\":\"Kopi Senja\",\"project_name\":\"Branding Kopi Senja\",\"scope\":[\"Logo\",\"5 desain feed IG\"],"
                                + "\"fee\":2000000,\"deadline\":\"2027-01-20\",\"revision_quota\":2}")
                        + "," + toolUse("t2", "submit_plan", "{\"steps\":[\"Baca brief\",\"Cek kapasitas\",\"Susun task\"]}") + "]")
                .reply("tool_use", "[" + toolUse("t3", "check_capacity",
                        "{\"start_date\":\"2027-01-11\",\"end_date\":\"2027-01-24\",\"weekly_limit_hours\":40}")
                        + "," + toolUse("t4", "list_tasks", "{}") + "]")
                .reply("tool_use", "["
                        + toolUse("t5", "create_project", "{\"name\":\"Branding Kopi Senja\",\"client_name\":\"Kopi Senja\",\"fee\":2000000,\"revision_quota\":2,\"scope\":[\"Logo\"]}") + ","
                        + toolUse("t6", "create_task", "{\"title\":\"Sketsa logo\",\"project_name\":\"Branding Kopi Senja\",\"deadline\":\"20 Jan\",\"estimated_hours\":6}") + ","
                        + toolUse("t7", "reschedule_task", "{\"task_id\":2,\"new_deadline\":\"2027-01-22\",\"reason\":\"minggu 11-17 Jan overload\"}") + ","
                        + toolUse("t8", "generate_quotation", "{\"client_name\":\"Kopi Senja\",\"project_name\":\"Branding Kopi Senja\",\"items\":[{\"description\":\"Logo\",\"amount\":1200000},{\"description\":\"5 feed IG\",\"amount\":800000}]}") + ","
                        + toolUse("t9", "delete_task", "{\"task_id\":1}") + "]")
                .reply("tool_use", "[" + toolUse("t10", "create_task",
                        "{\"title\":\"Sketsa logo\",\"project_name\":\"Branding Kopi Senja\",\"deadline\":\"2027-01-12\",\"estimated_hours\":6}") + "]")
                .reply("end_turn", "[{\"type\":\"text\",\"text\":\"Rencana siap: 1 proyek, 1 task, 1 jadwal digeser, 1 penawaran.\"}]");
    }
}
