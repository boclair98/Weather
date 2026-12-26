package com.example.WebSideProject.service;

import com.example.WebSideProject.dto.WarningReport;
import com.example.WebSideProject.dto.WarningReport.Alert;
import org.json.JSONArray;
import org.json.JSONObject;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** T6 is the full snapshot at T5, not the list of changes announced at tmFc. */
final class WarningBulletins {
    private static final DateTimeFormatter API_TIME = DateTimeFormatter.ofPattern("uuuuMMddHHmm")
            .withResolverStyle(ResolverStyle.STRICT);
    private static final Pattern DATE_TIME = Pattern.compile(
            "(\\d{4})\\s*년\\s*(\\d{1,2})\\s*월\\s*(\\d{1,2})\\s*일(?:\\(.\\))?\\s*(\\d{1,2})\\s*(?:시|:)\\s*(\\d{1,2})?");
    private static final Pattern LINE = Pattern.compile(
            "(?m)^\\s*[oO○●-]?\\s*([^:\\n：]+(?:경보|주의보|특보|경계보))\\s*[:：]\\s*(.+)$");

    private static final Pattern PART = Pattern.compile("\\((\\d+)\\)\\s*(.*?)(?=\\(\\d+\\)|$)", Pattern.DOTALL);
    private static final Pattern NONE = Pattern.compile("[oO○\\s]*(?:발효\\s*중인\\s*)?(?:기상)?(?:특보|해당사항)?\\s*없(?:음|습니다)[.]?");
    private static final Comparator<Notice> NEWEST_FIRST = Comparator.comparing(Notice::announced)
            .thenComparingInt(n -> n.row().optInt("tmSeq", 0)).reversed();

    private WarningBulletins() {}

    static WarningReport parse(String json, WeatherArea region, LocalDateTime now, String fetchedAt) {
        if (region.province().isEmpty()) return WarningReport.unavailable("");
        JSONObject response = new JSONObject(json).getJSONObject("response");
        JSONObject header = response.optJSONObject("header");
        if (header == null || !"00".equals(header.optString("resultCode"))) {
            return WarningReport.unavailable(region.label());
        }
        return fromRows(response.getJSONObject("body").getJSONObject("items").getJSONArray("item"),
                region, now, fetchedAt);
    }

    // The provider snapshot is read-only. Each region builds its own timeline.
    static WarningReport fromRows(JSONArray rows, WeatherArea region, LocalDateTime now, String fetchedAt) {
        Map<LocalDateTime, List<Notice>> byReference = new TreeMap<>();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.getJSONObject(i);
            LocalDateTime announced = time(row.optString("tmFc"));
            LocalDateTime reference = time(row.optString("t5"));
            if (announced == null || reference == null || announced.isAfter(now)) {
                return WarningReport.unavailable(region.label());
            }
            byReference.computeIfAbsent(reference, ignored -> new ArrayList<>())
                    .add(new Notice(announced, row, parseScope(row.optString("t6", ""), region)));
        }
        // The latest T6 controls the nationwide state. An earlier T2/T3 in the
        // same T5 group can still be the only record of a local activation.
        NavigableMap<LocalDateTime, Bulletin> timeline = new TreeMap<>();
        byReference.forEach((reference, notices) -> {
            notices.sort(NEWEST_FIRST);
            timeline.put(reference, new Bulletin(reference, notices, notices.get(0).scope()));
        });
        reconcileEarlyNotices(timeline, region);
        Bulletin current = timeline.values().stream().filter(b -> !b.reference().isAfter(now))
                .max(Comparator.comparing(Bulletin::reference)).orElse(null);
        if (current == null) return WarningReport.unavailable(region.label());

        List<Alert> alerts = new ArrayList<>();
        List<Bulletin> snapshots = timeline.values().stream()
                .filter(b -> b == current || b.reference().isAfter(now))
                .toList();
        Map<String, Integer> open = new LinkedHashMap<>();
        boolean incomplete = false;
        for (Bulletin bulletin : snapshots) {
            Scope scope = bulletin.scope();
            incomplete |= !scope.complete();
            // A change elsewhere does not terminate a continuing warning in this district.
            for (var entry : List.copyOf(open.entrySet())) {
                Alert previous = alerts.get(entry.getValue());
                Area next = scope.areas().get(entry.getKey());
                if (next != null && next.confirmed() == previous.confirmed()) continue;
                if (!scope.complete() && next == null) continue;
                alerts.set(entry.getValue(), new Alert(previous.title(), previous.area(), previous.confirmed(),
                        previous.announcedAt(), previous.effectiveAt(), previous.appliesFrom(), iso(bulletin.reference())));
                open.remove(entry.getKey());
            }
            for (var entry : scope.areas().entrySet()) {
                String title = entry.getKey();
                if (open.containsKey(title)) continue;
                Area area = entry.getValue();
                Change change = area.confirmed() ? findChange(timeline, bulletin, title, region) : null;
                LocalDateTime effective = change == null ? null : change.effective();
                // A single T5 snapshot can cover several numbered T3 activation times.
                // A preceding, explicit all-clear must still split two separate events.
                if (effective != null && clearedSince(timeline, bulletin, title, effective)) {
                    change = null;
                    effective = null;
                }
                LocalDateTime from = effective == null ? bulletin.reference() : effective;
                open.put(title, alerts.size());
                alerts.add(new Alert(title, area.text(), area.confirmed(), change == null ? null : iso(change.announced()),
                        iso(effective), iso(from), null));
            }
        }
        String status = incomplete ? "UNAVAILABLE"
                : alerts.stream().anyMatch(a -> a.overlaps(now, now.plusSeconds(1)) && a.confirmed())
                ? "ACTIVE" : alerts.stream().anyMatch(a -> !a.confirmed()) ? "CHECK_AREA"
                : alerts.isEmpty() ? "NONE" : "SCHEDULED";
        return new WarningReport(status, region.label(), fetchedAt, iso(current.announced()),
                iso(current.reference()), List.copyOf(alerts));
    }

    // T5 is the effective snapshot, not the time the forecaster wrote it. A notice
    // prepared before a newer, earlier-effective update cannot silently undo that
    // update. Carry it forward and apply only changes explicit for this region.
    private static void reconcileEarlyNotices(NavigableMap<LocalDateTime, Bulletin> timeline, WeatherArea region) {
        LocalDateTime lastAnnouncement = null;
        Scope preceding = null;
        for (var item : timeline.entrySet()) {
            Bulletin next = item.getValue();
            if (lastAnnouncement == null || !next.announced().isBefore(lastAnnouncement)) {
                lastAnnouncement = next.announced();
                preceding = next.scope();
                continue;
            }
            Map<String, Area> merged = new LinkedHashMap<>(preceding.areas());
            boolean complete = preceding.complete() && next.scope().complete();
            for (String title : preceding.areas().keySet()) {
                if (next.scope().areas().containsKey(title) || !withdraws(next, title, region)) continue;
                merged.remove(title);
            }
            for (var candidate : next.scope().areas().entrySet()) {
                String title = candidate.getKey();
                if (merged.containsKey(title)) continue;
                boolean withdrawn = timeline.headMap(next.reference()).values().stream()
                        .anyMatch(later -> later.announced().isAfter(next.announced()) && withdraws(later, title, region));
                if (withdrawn) continue;
                Change change = findChange(timeline, next, title, region);
                if (change == null || change.effective() == null || change.effective().isAfter(next.reference())) {
                    complete = false;
                    continue;
                }
                merged.put(title, candidate.getValue());
            }
            preceding = new Scope(complete, merged);
            item.setValue(new Bulletin(next.reference(), next.notices(), preceding));
        }
    }

    private static boolean withdraws(Bulletin bulletin, String title, WeatherArea region) {
        for (Notice notice : bulletin.notices()) {
            if (notice.scope().areas().containsKey(title)) return false;
            if (withdraws(notice, title, region)) return true;
        }
        return false;
    }

    private static boolean withdraws(Notice notice, String title, WeatherArea region) {
        JSONObject row = notice.row();
        String heading = row.optString("t1").replaceAll("\\s+", "");
        String phenomenon = title.replaceFirst("(주의보|경보)$", "");
        String otherGrade = phenomenon + (title.endsWith("주의보") ? "경보" : "주의보");
        for (String section : sections(row.optString("t2").replace("\\n", "\n")).values()) {
            String part = section.replaceAll("\\s+", "");
            String[] fields = part.split("[:：]", 2);
            String action = fields.length == 2 ? fields[0] : heading;
            boolean release = action.contains(title + "해제") || action.contains(title + "취소");
            Area replacement = notice.scope().areas().get(otherGrade);
            boolean replace = (action.contains("대치") || action.contains("변경"))
                    && action.contains(phenomenon) && !notice.scope().areas().containsKey(title)
                    && replacement != null && replacement.confirmed();
            if ((release || replace) && areas(fields[fields.length - 1]).stream()
                    .anyMatch(name -> region.matches(name) == WeatherArea.Match.YES)) return true;
        }
        return false;
    }

    private static boolean clearedSince(NavigableMap<LocalDateTime, Bulletin> timeline,
                                        Bulletin snapshot, String title, LocalDateTime effective) {
        if (!effective.isBefore(snapshot.reference())) return false;
        return timeline.subMap(effective, true, snapshot.reference(), false).values().stream()
                .anyMatch(prior -> prior.scope().complete() && !prior.scope().areas().containsKey(title));
    }

    private static Scope parseScope(String raw, WeatherArea region) {
        String text = raw.replace("\\n", "\n").replace("\\r", "")
                .replaceAll(",\\s*\\R\\s*", ", ").strip();
        if (NONE.matcher(text).matches()) return new Scope(true, Map.of());
        Map<String, Area> scopes = new LinkedHashMap<>();
        boolean complete = !text.isEmpty();
        for (String line : text.split("\\R")) {
            if (line.isBlank()) continue;
            Matcher match = LINE.matcher(line);
            if (!match.matches()) {
                complete = false;
                continue;
            }
            String title = match.group(1).replaceAll("\\s+", "");
            String affected = match.group(2);
            if (!balanced(affected) || affected.contains(":") || affected.contains("：")) complete = false;
            for (String area : areas(affected)) {
                if (!area.matches(".*[가-힣].*") || area.contains("주의보") || area.contains("경보")) complete = false;
                var coverage = region.matches(area);
                if (coverage == WeatherArea.Match.NO) continue;
                Area candidate = new Area(area, coverage == WeatherArea.Match.YES);
                scopes.merge(title, candidate, (a,b) -> a.confirmed() ? a : b);
            }
        }
        return new Scope(complete, scopes);
    }

    private static boolean balanced(String text) {
        int depth = 0;
        for (char c : text.toCharArray()) {
            if (c == '(') depth++;
            if (c == ')' && --depth < 0) return false;
        }
        return depth == 0;
    }

    // Only a continuous series of confirmed snapshots can supply an earlier start time.
    private static Change findChange(NavigableMap<LocalDateTime, Bulletin> timeline, Bulletin snapshot,
                                     String title, WeatherArea region) {
        List<Notice> continuous = new ArrayList<>();
        for (Bulletin value : timeline.headMap(snapshot.reference(), true).descendingMap().values()) {
            Area existing = value.scope().areas().get(title);
            if (existing == null || !existing.confirmed() || !value.scope().complete()) break;
            continuous.addAll(value.notices());
        }
        // A morning projection for 21:00 cannot retract a new 20:30 notice.
        // Once the effective interval is known, read its revisions in issue order.
        continuous.sort(NEWEST_FIRST);
        for (Notice notice : continuous) {
            Area original = notice.scope().areas().get(title);
            if (original == null || !original.confirmed() || !notice.scope().complete()) return null;
            Change change = localChange(notice, title, region);
            if (change != null) return change;
        }
        return null;
    }

    private static Change localChange(Notice notice, String title, WeatherArea region) {
        JSONObject row = notice.row();
        String heading = row.optString("t1").replaceAll("\\s+", "");
        String affected = row.optString("t2").replace("\\n", "\n").replace("\\r", "");
        for (var part : sections(affected).entrySet()) {
            String section = part.getValue().replaceAll("\\s+", "");
            String[] fields = section.split("[:：]", 2);
            // A multi-topic headline cannot identify an individual numbered action.
            String action = fields.length == 2 ? fields[0] : heading;
            if (!action.startsWith(title) || action.contains("해제") || action.contains("취소")) continue;
            if (fields.length == 1 && !action.matches(Pattern.quote(title) + "(?:발표|발효|대치|변경|변경발표)?")) continue;
            String area = fields[fields.length - 1];
            if (areas(area).stream().noneMatch(a -> region.matches(a) == WeatherArea.Match.YES)) continue;
            Map<String,String> times = sections(row.optString("t3").replace("\\n", "\n").replace("\\r", ""));
            String raw = times.getOrDefault(part.getKey(), times.getOrDefault("", ""));
            String timedAction = raw.split("[:：]", 2)[0].replaceAll("\\s+", "");
            if (timedAction.matches(".*(?:경보|주의보|특보).*") && !timedAction.startsWith(title)) {
                return new Change(notice.announced(), null);
            }
            return new Change(notice.announced(), effectiveTime(raw));
        }
        return null;
    }

    private static Map<String,String> sections(String text) {
        Matcher matcher = PART.matcher(text);
        Map<String,String> sections = new LinkedHashMap<>();
        while (matcher.find()) sections.put(matcher.group(1), matcher.group(2));
        return sections.isEmpty() ? Map.of("", text) : sections;
    }

    // Split provinces, preserving lists and nested exceptions such as 경기(광주, 수원).
    static List<String> areas(String text) {
        List<String> result = new ArrayList<>();
        int level = 0;
        int start = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '(') level++;
            if (c == ')') level--;
            if (level == 0 && c == ',') {
                result.add(text.substring(start, i).strip());
                start = i + 1;
            }
        }
        result.add(text.substring(start).strip());
        return result;
    }

    private static LocalDateTime time(String digits) {
        try {
            return LocalDateTime.parse(digits.strip(), API_TIME);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static LocalDateTime effectiveTime(String raw) {
        raw = raw.strip();
        if (raw.matches("\\d{12}")) return time(raw);
        Matcher match = DATE_TIME.matcher(raw);
        if (!match.find()) return null;
        try {
            LocalDateTime date = LocalDateTime.of(Integer.parseInt(match.group(1)), Integer.parseInt(match.group(2)),
                    Integer.parseInt(match.group(3)), Integer.parseInt(match.group(4)),
                    match.group(5) == null ? 0 : Integer.parseInt(match.group(5)));
            return match.find() ? null : date;
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static String iso(LocalDateTime time) {
        return time == null ? null : time.atOffset(ZoneOffset.ofHours(9)).toString();
    }

    private record Notice(LocalDateTime announced, JSONObject row, Scope scope) {}
    private record Bulletin(LocalDateTime reference, List<Notice> notices, Scope scope) {
        LocalDateTime announced() { return notices.get(0).announced(); }
    }
    private record Scope(boolean complete, Map<String,Area> areas) {}
    private record Change(LocalDateTime announced, LocalDateTime effective) {}
    private record Area(String text, boolean confirmed) {}
}
