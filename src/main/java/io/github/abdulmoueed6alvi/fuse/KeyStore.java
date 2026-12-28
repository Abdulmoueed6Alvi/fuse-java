package io.github.abdulmoueed6alvi.fuse;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The keys of a Fuse, with weights divided by their sum. */
final class KeyStore {
    final List<Key> keys = new ArrayList<>();
    private final Map<String, Key> byId = new HashMap<>();

    KeyStore(List<?> specs) {
        double total = 0;
        for (Object spec : specs) {
            Key key = Key.create(spec);
            keys.add(key);
            byId.put(key.id, key);
            total += key.weight;
        }
        for (Key key : keys) {
            key.weight /= total;
        }
    }

    Key get(String id) {
        return byId.get(id);
    }
}
