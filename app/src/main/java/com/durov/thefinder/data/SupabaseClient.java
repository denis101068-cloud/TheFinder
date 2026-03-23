package com.durov.thefinder.data;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public class SupabaseClient {

    private static final String BASE_URL = "https://varjvazplnphxbtiinex.supabase.co/rest/v1/";
    private static final String API_KEY  = "sb_publishable_9XHfieAhJTEDFuaD1fw-pA__NUU94FD";

    // GET with optional query params, e.g. "phone=eq.79001234567"
    public static JSONArray get(String table, String query) throws Exception {
        String urlStr = BASE_URL + table + (query != null ? "?" + query : "");
        HttpURLConnection conn = open(urlStr, "GET");
        return new JSONArray(readResponse(conn));
    }

    // POST — insert row, returns inserted row
    public static JSONObject post(String table, JSONObject body) throws Exception {
        HttpURLConnection conn = open(BASE_URL + table, "POST");
        conn.setRequestProperty("Prefer", "return=representation");
        writeBody(conn, body.toString());
        String resp = readResponse(conn);
        JSONArray arr = new JSONArray(resp);
        return arr.getJSONObject(0);
    }

    // PATCH — update rows matching query
    public static void patch(String table, String query, JSONObject body) throws Exception {
        String urlStr = BASE_URL + table + "?" + query;
        HttpURLConnection conn = open(urlStr, "PATCH");
        conn.setRequestProperty("Prefer", "return=minimal");
        writeBody(conn, body.toString());
        conn.getResponseCode(); // execute
    }

    // DELETE — delete rows matching query
    public static void delete(String table, String query) throws Exception {
        String urlStr = BASE_URL + table + "?" + query;
        HttpURLConnection conn = open(urlStr, "DELETE");
        conn.getResponseCode();
    }

    private static HttpURLConnection open(String urlStr, String method) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod(method);
        conn.setRequestProperty("apikey", API_KEY);
        conn.setRequestProperty("Authorization", "Bearer " + API_KEY);
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("Accept", "application/json");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(10000);
        return conn;
    }

    private static void writeBody(HttpURLConnection conn, String json) throws Exception {
        conn.setDoOutput(true);
        try (OutputStream os = conn.getOutputStream()) {
            os.write(json.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static String readResponse(HttpURLConnection conn) throws Exception {
        int code = conn.getResponseCode();
        BufferedReader br = new BufferedReader(new InputStreamReader(
            code >= 400 ? conn.getErrorStream() : conn.getInputStream(),
            StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line);
        br.close();
        if (code >= 400) throw new Exception("Supabase error " + code + ": " + sb);
        return sb.toString();
    }
}
