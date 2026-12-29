package com.thorgarage.launcher;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** Official updates only: the developer's Kickstarter posts and Steam announcements. */
final class News {
    static final String KICKSTARTER = "https://www.kickstarter.com/projects/night-runners/night-runners/posts.atom";
    static final String STEAM = "https://api.steampowered.com/ISteamNews/GetNewsForApp/v2/?appid=2707900&count=10&maxlength=400&feeds=steam_community_announcements";
    private News() {}

    /** One source failing doesn't hide the other. Throws only if both fail. */
    static JSONArray fetch() throws IOException, JSONException {
        List<JSONObject> all = new ArrayList<JSONObject>();
        IOException error = null;
        try { all.addAll(kickstarter(Itch.publicPage(KICKSTARTER))); } catch (IOException e) { error = e; } catch (JSONException e) { error = new IOException("The news feed sent something unexpected."); }
        try { all.addAll(steam(Itch.publicPage(STEAM))); } catch (IOException e) { error = e; } catch (JSONException e) { error = new IOException("The news feed sent something unexpected."); }
        if (all.isEmpty()) throw error != null ? error : new IOException("No posts found.");
        Collections.sort(all, new Comparator<JSONObject>() { public int compare(JSONObject a, JSONObject b) {
            return b.optString("date").compareTo(a.optString("date"));
        } });
        JSONArray out = new JSONArray();
        for (int i = 0; i < all.size() && i < 15; i++) out.put(all.get(i));
        return out;
    }

    static List<JSONObject> kickstarter(String xml) throws IOException, JSONException {
        List<JSONObject> out = new ArrayList<JSONObject>();
        if (xml.contains("<!DOCTYPE")) throw new IOException("Kickstarter didn't send its news feed."); // also rules out entity tricks
        try {
            NodeList entries = javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(new ByteArrayInputStream(xml.getBytes("UTF-8"))).getElementsByTagName("entry");
            for (int i = 0; i < entries.getLength(); i++) {
                Element e = (Element) entries.item(i);
                NodeList links = e.getElementsByTagName("link");
                String url = links.getLength() == 0 ? "" : ((Element) links.item(0)).getAttribute("href");
                add(out, "Kickstarter", value(e, "title"), value(e, "published"), value(e, "content"), url);
            }
        } catch (org.xml.sax.SAXException e) { throw new IOException("Kickstarter didn't send its news feed."); }
        catch (javax.xml.parsers.ParserConfigurationException e) { throw new IOException(e.getMessage()); }
        return out;
    }

    static List<JSONObject> steam(String json) throws JSONException {
        List<JSONObject> out = new ArrayList<JSONObject>();
        JSONObject app = new JSONObject(json).optJSONObject("appnews");
        JSONArray items = app == null ? null : app.optJSONArray("newsitems");
        SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        iso.setTimeZone(TimeZone.getTimeZone("UTC"));
        if (items != null) for (int i = 0; i < items.length(); i++) {
            JSONObject n = items.getJSONObject(i);
            add(out, "Steam", n.optString("title"), iso.format(new Date(n.optLong("date") * 1000)), n.optString("contents"), n.optString("url"));
        }
        return out;
    }

    private static String value(Element e, String tag) {
        NodeList l = e.getElementsByTagName(tag);
        return l.getLength() == 0 ? "" : l.item(0).getTextContent().trim();
    }

    private static void add(List<JSONObject> out, String from, String title, String date, String body, String url) throws JSONException {
        if (title.isEmpty() || !allowed(url)) return;
        String t = body.replaceAll("(?s)<[^>]*>", " ").replaceAll("\\[/?[^\\]]*\\]", " ").replaceAll("\\{STEAM_[^}]*\\}\\S*", " ").replaceAll("https?://\\S+", " ")
            .replace("&nbsp;", " ").replace("&amp;", "&").replace("&#39;", "'").replace("&quot;", "\"").replaceAll("\\s+", " ").trim();
        if (t.length() > 180) t = t.substring(0, Math.max(120, t.lastIndexOf(' ', 180))).trim() + "...";
        out.add(new JSONObject().put("from", from).put("title", title).put("date", date).put("text", t).put("url", url));
    }

    /** The app only opens posts on these sites. */
    static boolean allowed(String url) {
        return url.startsWith("https://www.kickstarter.com/projects/night-runners/") || url.startsWith("https://store.steampowered.com/")
            || url.startsWith("https://steamcommunity.com/") || url.startsWith("https://steamstore-a.akamaihd.net/news/");
    }
}
