//! Prevody nastaveni ze starsich verzi (vydeleno ze settings.rs).

/// Do verze 2 mely klavesy barvu vzdy nastavenou a o vyplni rozhodoval (kratce) prepinac `key_fill`.
/// Barva se vymaze (= bez vyplne), kdyz byl prepinac vypnuty, nebo u stareho souboru (`old`) neexistoval.
pub(super) fn drop_unfilled_key_color(obj: &mut serde_json::Map<String, serde_json::Value>, old: bool) {
    let unfilled = match obj.get("key_fill").and_then(|v| v.as_bool()) {
        Some(on) => !on,
        None => old,
    };
    if unfilled && obj.contains_key("custom_key") {
        obj.insert("custom_key".to_string(), serde_json::Value::String(String::new()));
    }
}

/// Totez pro cely ulozeny soubor vcetne slotu stylu.
pub(super) fn migrate_key_color(root: &mut serde_json::Value) {
    let Some(obj) = root.as_object_mut() else { return };
    let old = obj.get("settings_version").and_then(|v| v.as_u64()).is_some_and(|v| v < 3);
    drop_unfilled_key_color(obj, old);
    if let Some(slots) = obj.get_mut("style_slots").and_then(|v| v.as_array_mut()) {
        for slot in slots.iter_mut().filter_map(|s| s.as_object_mut()) {
            drop_unfilled_key_color(slot, old);
        }
    }
    drop_default_special_outline(obj);
    gradient_second_colors(obj);
}

/// Do verze 4 se druha barva pri tahu a po uspesnem tahu stridala po klavesach; nyni je vychozi prechod.
pub(super) fn gradient_second_colors(root: &mut serde_json::Map<String, serde_json::Value>) {
    if !root.get("settings_version").and_then(|v| v.as_u64()).is_some_and(|v| v < 5) {
        return;
    }
    let gradient = |obj: &mut serde_json::Map<String, serde_json::Value>| {
        for k in ["color2_swipe", "color2_done"] {
            if obj.contains_key(k) {
                obj.insert(k.to_string(), serde_json::Value::String("grad".to_string()));
            }
        }
    };
    gradient(root);
    if let Some(slots) = root.get_mut("style_slots").and_then(|v| v.as_array_mut()) {
        for slot in slots.iter_mut().filter_map(|s| s.as_object_mut()) {
            gradient(slot);
        }
    }
}

/// Do verze 3 mely ulozene profily 1-5 z drivejsiho vychoziho vzhledu zapnuty obrys specialnich klaves.
/// Dnesni vychozi vzhled je bez obrysu, proto se v profilech jednou vypne.
pub(super) fn drop_default_special_outline(root: &mut serde_json::Map<String, serde_json::Value>) {
    if !root.get("settings_version").and_then(|v| v.as_u64()).is_some_and(|v| v < 4) {
        return;
    }
    if let Some(slots) = root.get_mut("style_slots").and_then(|v| v.as_array_mut()) {
        for slot in slots.iter_mut().filter_map(|s| s.as_object_mut()) {
            if slot.contains_key("special_outline") {
                slot.insert("special_outline".to_string(), serde_json::Value::Bool(false));
            }
        }
    }
}
