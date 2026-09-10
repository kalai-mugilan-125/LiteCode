package com.editor.core;

import javafx.application.Platform;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.logging.Logger;

/**
 * A lightweight, typed, thread-safe publish/subscribe event bus for the editor.
 *
 * <h3>Usage:</h3>
 * <pre>{@code
 * EventBus bus = EditorContext.getInstance().getEventBus();
 *
 * // Subscribe (always called on JavaFX Application Thread)
 * bus.subscribe(EditorEvent.FILE_SAVED, payload -> {
 *     Path savedPath = (Path) payload;
 *     statusBar.flash("Saved: " + savedPath.getFileName());
 * });
 *
 * // Publish (safe from any thread)
 * bus.publish(EditorEvent.FILE_SAVED, path);
 * }</pre>
 *
 * <p>All subscriber callbacks are <b>always dispatched on the JavaFX Application Thread</b>
 * via {@link Platform#runLater}, so subscribers do not need to marshal themselves.
 *
 * <p>This class is <b>thread-safe</b> and designed for single-process use only.
 */
public final class EventBus {

    private static final Logger LOG = Logger.getLogger(EventBus.class.getName());

    /**
     * Maps each event type to its list of subscribers.
     * Uses {@link ConcurrentHashMap} for safe concurrent publish/subscribe.
     * Uses {@link CopyOnWriteArrayList} so iterating is safe even if a subscriber
     * modifies the list (e.g. subscribes or unsubscribes from within a callback).
     */
    private final Map<EditorEvent, CopyOnWriteArrayList<Consumer<Object>>> subscribers =
            new ConcurrentHashMap<>();

    /**
     * Subscribes to an event type.
     *
     * <p>The {@code handler} will be invoked on the <em>JavaFX Application Thread</em>
     * every time the given event is published. The payload type is defined by
     * {@link EditorEvent#payloadType} — cast accordingly.
     *
     * @param event   the event to subscribe to
     * @param handler the callback to invoke; receives the event payload
     */
    @SuppressWarnings("unchecked")
    public <T> void subscribe(EditorEvent event, Consumer<T> handler) {
        Objects.requireNonNull(event, "event must not be null");
        Objects.requireNonNull(handler, "handler must not be null");
        subscribers
                .computeIfAbsent(event, k -> new CopyOnWriteArrayList<>())
                .add((Consumer<Object>) handler);
    }

    /**
     * Unsubscribes a previously registered handler from an event.
     *
     * @param event   the event type to unsubscribe from
     * @param handler the exact handler instance passed to {@link #subscribe}
     */
    @SuppressWarnings("unchecked")
    public <T> void unsubscribe(EditorEvent event, Consumer<T> handler) {
        Objects.requireNonNull(event, "event must not be null");
        List<Consumer<Object>> list = subscribers.get(event);
        if (list != null) {
            list.remove(handler);
        }
    }

    /**
     * Publishes an event, delivering it to all current subscribers.
     *
     * <p>This method is safe to call from <em>any thread</em>, including background
     * threads, the FX Application Thread, or daemon threads. Delivery is always
     * marshalled to the JavaFX Application Thread via {@link Platform#runLater}.
     *
     * @param event   the event type to publish
     * @param payload the event payload (must match {@link EditorEvent#payloadType})
     */
    public void publish(EditorEvent event, Object payload) {
        Objects.requireNonNull(event, "event must not be null");

        List<Consumer<Object>> list = subscribers.get(event);
        if (list == null || list.isEmpty()) return;

        // Always dispatch on FX thread for safe UI access
        if (Platform.isFxApplicationThread()) {
            deliverToAll(event, payload, list);
        } else {
            Platform.runLater(() -> deliverToAll(event, payload, list));
        }
    }

    /** Delivers the event to all subscribers, catching and logging individual failures. */
    private void deliverToAll(EditorEvent event, Object payload,
                              List<Consumer<Object>> list) {
        for (Consumer<Object> handler : list) {
            try {
                handler.accept(payload);
            } catch (Exception ex) {
                LOG.warning("[EventBus] Subscriber threw exception on event " + event + ": " + ex.getMessage());
            }
        }
    }

    /**
     * Removes all subscribers for all events.
     * Typically called on application shutdown.
     */
    public void clearAll() {
        subscribers.clear();
    }
}
