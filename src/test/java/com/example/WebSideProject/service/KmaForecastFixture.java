package com.example.WebSideProject.service;

import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;

/** Add the KMA identity fields repeated on each hour, preserving deliberate mismatches. */
final class KmaForecastFixture {
    private KmaForecastFixture() {}

    static String forRequest(URI url, String json) {
        JSONObject response = new JSONObject(json);
        identify(url, response.getJSONObject("response").getJSONObject("body")
                .getJSONObject("items").getJSONArray("item"));
        return response.toString();
    }

    static void identify(URI url, JSONArray rows) {
        var query = UriComponentsBuilder.fromUri(url).build().getQueryParams();
        for (int index = 0; index < rows.length(); index++) {
            JSONObject row = rows.getJSONObject(index);
            if (!row.has("baseDate")) row.put("baseDate", query.getFirst("base_date"));
            if (!row.has("baseTime")) row.put("baseTime", query.getFirst("base_time"));
            if (!row.has("nx")) row.put("nx", Integer.parseInt(query.getFirst("nx")));
            if (!row.has("ny")) row.put("ny", Integer.parseInt(query.getFirst("ny")));
        }
    }
}
