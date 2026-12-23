package es.diego.llamadas;

import android.content.Context;
import android.telephony.PhoneNumberUtils;
import android.telephony.TelephonyManager;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** A local snapshot of every phone number belonging to a selected contact. */
final class ContactExclusions {
    static final class Entry {
        final String id, name;
        final List<String> numbers;
        Entry(String id, String name, List<String> numbers) {
            this.id = id; this.name = name; this.numbers = numbers;
        }
    }
    static List<Entry> list(Context context) {
        List<Entry> entries = new ArrayList<>();
        context.getSharedPreferences("excluded_contacts", 0).getAll().forEach((id, value) -> {
            try {
                JSONObject data = new JSONObject((String)value);
                JSONArray phones = data.getJSONArray("numbers");
                List<String> numbers = new ArrayList<>();
                for (int i = 0; i < phones.length(); i++) numbers.add(phones.getString(i));
                entries.add(new Entry(id, data.getString("name"), numbers));
            } catch (Exception ignored) { /* Ignore malformed entries. */ }
        });
        entries.sort(Comparator.comparing(e -> e.name.toLowerCase(Locale.ROOT)));
        return entries;
    }
    static void save(Context context, Entry entry) {
        try {
            JSONObject data = new JSONObject().put("name", entry.name).put("numbers", new JSONArray(entry.numbers));
            context.getSharedPreferences("excluded_contacts", 0).edit().putString(entry.id, data.toString()).apply();
        } catch (org.json.JSONException e) { throw new IllegalArgumentException(e); }
    }
    static void remove(Context context, String id) {
        context.getSharedPreferences("excluded_contacts", 0).edit().remove(id).apply();
    }
    static boolean contains(Context context, String number) {
        if (number == null || number.isBlank()) return false;
        TelephonyManager telephony = context.getSystemService(TelephonyManager.class);
        String region = telephony == null ? "" : telephony.getNetworkCountryIso();
        if (region == null || region.isEmpty()) region = Locale.getDefault().getCountry();
        for (Entry entry : list(context)) for (String saved : entry.numbers) {
            if (PhoneNumberUtils.areSamePhoneNumber(number, saved, region.toUpperCase(Locale.ROOT))) return true;
        }
        return false;
    }
    private ContactExclusions() {}
}
