package com.siit.recipeapp.ui.cooking;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;

import com.siit.recipeapp.data.remote.UserDataSession;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Iterator;

// Lokalno cuvanje napretka kuvanja po korisniku i receptu.
public class CookingSessionStore {

    private final SharedPreferences settings;
    private final String key;
    private final int bootCount;

    public CookingSessionStore(Context context, String recipeId) {
        settings = context.getSharedPreferences("cooking_sessions", Context.MODE_PRIVATE);
        key = String.valueOf(UserDataSession.currentOwnerId(context)) + ":" + recipeId;
        bootCount = Settings.Global.getInt(context.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
    }

    public boolean exists() {
        return settings.contains(key);
    }

    public Bundle load() {
        Bundle session = new Bundle();
        Bundle timers = new Bundle();
        session.putBundle("timers", timers);

        try {
            JSONObject data = new JSONObject(settings.getString(key, "{}"));
            session.putInt("page", data.optInt("page", 1));

            // Posle restarta telefona stari elapsedRealtime rokovi vise ne vaze.
            if (data.optInt("boot", -1) != bootCount) return session;

            JSONObject values = data.optJSONObject("timers");
            if (values == null) return session;

            Iterator<String> keys = values.keys();
            while (keys.hasNext()) {
                String step = keys.next();
                JSONObject value = values.getJSONObject(step);
                Bundle timer = new Bundle();
                timer.putString("id", value.getString("id"));
                timer.putString("title", value.optString("title"));
                timer.putInt("page", value.getInt("page"));
                timer.putLong("deadline", value.getLong("deadline"));
                timers.putBundle(step, timer);
            }
        } catch (JSONException error) {
            Log.e("CookingSessionStore", "Could not load cooking session", error);
        }
        return session;
    }

    public void save(int page, Bundle timers) {
        try {
            JSONObject values = new JSONObject();
            for (String step : timers.keySet()) {
                Bundle timer = timers.getBundle(step);
                if (timer == null) continue;
                JSONObject value = new JSONObject();
                value.put("id", timer.getString("id"));
                value.put("title", timer.getString("title", ""));
                value.put("page", timer.getInt("page"));
                value.put("deadline", timer.getLong("deadline"));
                values.put(step, value);
            }
            JSONObject data = new JSONObject();
            data.put("page", page);
            data.put("boot", bootCount);
            data.put("timers", values);
            settings.edit().putString(key, data.toString()).apply();
        } catch (JSONException error) {
            Log.e("CookingSessionStore", "Could not save cooking session", error);
        }
    }

    public void remove() {
        settings.edit().remove(key).apply();
    }
}
