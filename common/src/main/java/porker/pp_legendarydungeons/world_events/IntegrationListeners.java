package porker.pp_legendarydungeons.world_events;

import porker.pp_legendarydungeons.api.worldevents.WorldEventTypes.Subscription;
import porker.pp_legendarydungeons.LegendaryDungeons;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/** Listener dispatch for integration services. Publish after updating saved state. */
final class IntegrationListeners<T> {
    private record Entry<T>(Consumer<T> listener) {}
    private final CopyOnWriteArrayList<Entry<T>> listeners = new CopyOnWriteArrayList<>();

    Subscription subscribe(Consumer<T> listener) {
        var entry = new Entry<>(java.util.Objects.requireNonNull(listener));
        listeners.add(entry);
        return () -> listeners.removeIf(candidate -> candidate == entry);
    }

    void publish(T value) {
        for (var entry : listeners) {
            try {
                entry.listener.accept(value);
            } catch (RuntimeException ex) {
                LegendaryDungeons.LOGGER.error("World event integration listener failed", ex);
            }
        }
    }

    void clear() {
        listeners.clear();
    }
}
