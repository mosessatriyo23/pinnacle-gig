package com.rplbo.ukdw.todolistfix.agent;

/** Penerima event trace. Di JavaFX, bungkus dengan Platform.runLater(). */
@FunctionalInterface
public interface AgentListener {
    void onEvent(AgentEvent event);

    AgentListener NONE = e -> {};
}
