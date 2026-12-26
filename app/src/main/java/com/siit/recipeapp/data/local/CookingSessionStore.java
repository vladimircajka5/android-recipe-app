package com.siit.recipeapp.data.local;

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

    // Svojstva

    private final String key;
    private final int bootCount;

    // Veze

    private final SharedPreferences settings;


    // Constructor

    public CookingSessionStore(Context context, String recipeId) {
        // Sesije se cuvaju lokalno, odvojeno od recepata u Room bazi.
        settings = context.getSharedPreferences("cooking_sessions", Context.MODE_PRIVATE);
        // Svaki par korisnik - recept ima zaseban zapis.
        key = String.valueOf(UserDataSession.currentOwnerId(context)) + ":" + recipeId;
        // Broj pokretanja uredjaja omogucava proveru sacuvanih rokova tajmera.
        bootCount = Settings.Global.getInt(context.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
    }


    // ===== Citanje =====

    public boolean exists() {
        return settings.contains(key);
    }

    public Bundle load() {
        // Podrazumevano stanje sesije sadrzi praznu kolekciju tajmera.
        Bundle session = new Bundle();
        Bundle timers = new Bundle();
        session.putBundle("timers", timers);

        try {
            // Citanje JSON zapisa i obnova poslednjeg koraka
            JSONObject data = new JSONObject(settings.getString(key, "{}"));
            session.putInt("page", data.optInt("page", 1));

            // Posle restarta telefona stari elapsedRealtime rokovi vise ne vaze.
            if (data.optInt("boot", -1) != bootCount) return session;

            // Obnova tajmera samo ako rokovi pripadaju trenutnom pokretanju uredjaja.
            JSONObject values = data.optJSONObject("timers");
            if (values == null) return session;

            restoreTimers(values, timers);
        } catch (JSONException error) {
            Log.e("CookingSessionStore", "Could not load cooking session", error);
        }
        return session;
    }

    // Popunjava postojeci Bundle tajmerima iz JSON zapisa.
    private void restoreTimers(JSONObject values, Bundle timers) throws JSONException {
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
    }


    // ===== Cuvanje =====

    public void save(int page, Bundle timers) {
        try {
            // Pretvaranje aktivnih tajmera u JSON
            JSONObject values = timersToJson(timers);

            // Cuvanje koraka, broja pokretanja uredjaja i svih tajmera u jednom zapisu
            JSONObject data = new JSONObject();
            data.put("page", page);
            data.put("boot", bootCount);
            data.put("timers", values);
            // apply odmah menja podatke u memoriji, a upis na disk obavlja asinhrono.
            settings.edit().putString(key, data.toString()).apply();
        } catch (JSONException error) {
            Log.e("CookingSessionStore", "Could not save cooking session", error);
        }
    }

    private JSONObject timersToJson(Bundle timers) throws JSONException {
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

        return values;
    }


    // ===== Brisanje =====

    public void remove() {
        settings.edit().remove(key).apply();
    }
}
