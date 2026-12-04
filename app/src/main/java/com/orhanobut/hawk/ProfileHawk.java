package com.orhanobut.hawk;

import android.content.Context;

import java.util.HashMap;
import java.util.Map;

/** Allows Hawk to use its existing encryption format with a separate key for each account. */
public final class ProfileHawk {
    private ProfileHawk() {}

    public interface Profile {
        String current();
        Context context(String profile);
    }

    public static void initialize(Context app, Storage storage, Profile profile) {
        Hawk.init(app).setStorage(storage).setEncryption(new Encryption() {
            private final Map<String, Encryption> encryptions = new HashMap<>();

            private synchronized Encryption current() {
                String id = profile.current();
                Encryption existing = encryptions.get(id);
                if (existing != null) return existing;
                Encryption next = new ConcealEncryption(profile.context(id));
                if (!next.init()) next = new NoEncryption();
                encryptions.put(id, next);
                return next;
            }

            @Override public boolean init() { return true; }

            @Override public String encrypt(String key, String value) throws Exception {
                return current().encrypt(key, value);
            }

            @Override public String decrypt(String key, String value) throws Exception {
                return current().decrypt(key, value);
            }
        }).build();
    }
}
