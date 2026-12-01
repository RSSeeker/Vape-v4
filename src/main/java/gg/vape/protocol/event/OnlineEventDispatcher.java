package gg.vape.protocol.event;

import gg.vape.Vape;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/** Dispatch network events without allowing one faulty listener to hide the rest. */
public class OnlineEventDispatcher {
    private final Map<Class<? extends OnlineEvent>, List<Consumer<OnlineEvent>>> listeners =
            new ConcurrentHashMap<Class<? extends OnlineEvent>, List<Consumer<OnlineEvent>>>();
    public static final OnlineEventDispatcher O = new OnlineEventDispatcher();

    public <T extends OnlineEvent> void G(T event) {
        List<Consumer<OnlineEvent>> registered = this.listeners.get(event.getClass());
        if (registered == null) return;
        for (Consumer<OnlineEvent> listener : registered) {
            try {
                listener.accept(event);
            } catch (Throwable failure) {
                Vape.logThrowable(failure);
            }
        }
    }

    @SuppressWarnings("unchecked")
    public <T extends OnlineEvent> void M(Class<T> type, Consumer<T> listener) {
        this.listeners.computeIfAbsent(type, ignored -> new CopyOnWriteArrayList<Consumer<OnlineEvent>>())
                .add((Consumer<OnlineEvent>)(Consumer<?>)listener);
    }
}
