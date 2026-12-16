package com.yq.travel.entity.dto.visitor;

import java.util.List;
import java.util.regex.Pattern;

/**
 * day 从 1 开始，时间为当地 HH:mm。经纬度与路线均为 GCJ-02；
 * 交通字段描述从同一天上一站到此站的真实路段，未知时不补直线或零距离。
 */
public record Visit(int day, String start, String end, String name, String address,
                    Double longitude, Double latitude, String reason, String poiId,
                    Integer meters, Integer seconds, List<String> polyline, String mode) {
    private static final Pattern CLOCK = Pattern.compile("(?:[01][0-9]|2[0-3]):[0-5][0-9]");
    private static final Pattern POINT = Pattern.compile("-?[0-9]{1,3}(?:[.][0-9]{1,12})?,-?[0-9]{1,2}(?:[.][0-9]{1,12})?");

    public Visit {
        if (day < 1 || day > 30 || name == null || name.isBlank() || name.length() > 200
                || start == null || end == null || !CLOCK.matcher(start).matches()
                || !CLOCK.matcher(end).matches() || start.compareTo(end) >= 0
                || (address != null && address.length() > 500) || (reason != null && reason.length() > 500)
                || (poiId != null && poiId.length() > 128) || (mode != null && mode.length() > 64)) {
            throw new IllegalArgumentException("请核对活动信息和起止时间");
        }
        name = name.strip();
        if ((longitude == null) != (latitude == null)
                || longitude != null && !validPoint(longitude, latitude)) {
            throw new IllegalArgumentException("地点坐标无效");
        }
        if (meters != null && meters < 0 || seconds != null && seconds < 0
                || polyline != null && polyline.size() > 256) {
            throw new IllegalArgumentException("请核对路程和交通耗时");
        }
        polyline = polyline == null ? List.of() : List.copyOf(polyline);
        for (String point : polyline) {
            if (!POINT.matcher(point).matches()) throw new IllegalArgumentException("路线坐标格式无效");
            int comma = point.indexOf(',');
            if (!validPoint(Double.parseDouble(point.substring(0, comma)), Double.parseDouble(point.substring(comma + 1)))) {
                throw new IllegalArgumentException("路线坐标超出范围");
            }
        }
    }

    private static boolean validPoint(double longitude, double latitude) {
        return Math.abs(longitude) <= 180 && Math.abs(latitude) <= 90;
    }
}
