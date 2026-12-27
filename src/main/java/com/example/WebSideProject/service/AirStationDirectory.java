package com.example.WebSideProject.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Match official urban station boundaries. A shared name alone cannot locate a dong. */
@Slf4j
final class AirStationDirectory {
    private static final Map<String, Station> STATIONS = load();
    private AirStationDirectory() {}

    enum Basis { UNAVAILABLE, REGIONAL_REFERENCE, DISTRICT_MATCH, LOCATION_MATCH }

    record Match(Basis basis, String area) {}
    private record Station(String name, String district, String ward) {}

    static Match match(WeatherArea address, String name) {
        String province = address.province();
        Station station = STATIONS.get(province + "\t" + name);
        String requested = address.district();
        if (station == null) {
            // District names such as 강남구 are unique within the province.
            boolean direct = requested.equals(name) && (name.endsWith("시") || name.endsWith("군") || name.endsWith("구"));
            return direct ? new Match(Basis.LOCATION_MATCH, province + " " + name)
                    : new Match(Basis.REGIONAL_REFERENCE, province);
        }

        // Sejong has no separate autonomous district. A different town is only a reference.
        if ("세종".equals(province)) {
            return new Match(address.hasUnit(station.name()) ? Basis.LOCATION_MATCH : Basis.REGIONAL_REFERENCE, province);
        }
        String area = province + " " + station.district()
                + (station.ward().isEmpty() ? "" : " " + station.ward());
        String ward = requested.endsWith("시") ? address.units().stream()
                .filter(unit -> unit.endsWith("구")).findFirst().orElse("") : "";
        boolean same = station.district().equals(requested)
                && (ward.isEmpty() || station.ward().equals(ward));
        if (!same) return new Match(Basis.REGIONAL_REFERENCE, area);
        boolean exact = requested.equals(station.name()) || address.hasUnit(station.name());
        return new Match(exact ? Basis.LOCATION_MATCH : Basis.DISTRICT_MATCH, area);
    }

    private static Map<String, Station> load() {
        var resource = new ClassPathResource("air-stations.tsv");
        try (var input = new BufferedReader(new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8))) {
            var stations = new HashMap<String, Station>();
            for (String row; (row = input.readLine()) != null; ) {
                String[] fields = row.split("\t");
                if (fields.length != 3) throw new IOException("Invalid station directory");
                String[] area = fields[2].split(" ", 2);
                String name = fields[1].split("\\(", 2)[0];
                var station = new Station(name, area[0], area.length == 2 ? area[1] : "");
                stations.put(fields[0] + "\t" + fields[1], station);
                stations.put(fields[0] + "\t" + name, station);
            }
            return Map.copyOf(stations);
        } catch (IOException unavailable) {
            log.warn("측정소 관할 목록을 읽지 못해 시군구 이름 일치와 시도 참고 자료만 제공합니다.");
            return Map.of();
        }
    }
}
