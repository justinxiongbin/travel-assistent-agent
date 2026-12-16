package com.yq.travel.framework.utils;

import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.util.ObjectUtils;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

public class Tools {
	
	public static String formatDate(LocalDate time, String pattern) {
		try {
			DateTimeFormatter formatter = DateTimeFormatter.ofPattern(pattern);
			return time.format(formatter);
		} catch (Exception e) {
			return null;
		}
	}
	
	public static String formatDateTime(LocalDateTime time, String pattern) {
		try {
			DateTimeFormatter formatter = DateTimeFormatter.ofPattern(pattern);
			return time.format(formatter);
		} catch (Exception e) {
			return null;
		}
	}

    /**
     * 方法描述 隐藏银行卡号中间的字符串（使�?号），显示前四后�?
     *
     * @param cardNo
     * @return
     */
    public static String hideCardNo(String cardNo) {
        if (StringUtils.isBlank(cardNo)) {
            return cardNo;
        }
        int length = cardNo.length();
        int beforeLength = 4;
        int afterLength = 4;
        //替换字符串，当前使用�?�?
        String replaceSymbol = "*";
        StringBuffer sb = new StringBuffer();
        for (int i = 0; i < length; i++) {
            if (i < beforeLength || i >= (length - afterLength)) {
                sb.append(cardNo.charAt(i));
            } else {
                sb.append(replaceSymbol);
            }
        }
        return sb.toString();
    }

    public static String encode(String s) {
        String str = "";
        try {
            str = URLEncoder.encode(s, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            e.printStackTrace();
        }
        return str;
    }

    public static String decode(String s) {
        String str = "";
        try {
            str = URLDecoder.decode(s, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            e.printStackTrace();
        }
        return str;
    }

    /* 获取guid */
    public static String getGuid() {
        UUID uuid = UUID.randomUUID();
        return uuid.toString().toLowerCase();
    }

    /* 获取guid */
    public static String guid() {
        UUID uuid = UUID.randomUUID();
        return uuid.toString().toLowerCase().replace("-", "");
    }

    /**
     * @param startTime
     * @param endTime
     * @param str       d h m s
     * @return
     */
    public static Long dateDiff(Date startTime, Date endTime, String str) {
        long nd = 1000 * 24 * 60 * 60;// 一天的毫秒�?
        long nh = 1000 * 60 * 60;// 一小时的毫秒数
        long nm = 1000 * 60;// 一分钟的毫秒数
        long ns = 1000;// 一秒钟的毫秒数
        long diff;
        long day = 0;
        long hour = 0;
        long min = 0;
        long sec = 0;
        // 获得两个时间的毫秒时间差�?
        try {
            diff = endTime.getTime() - startTime.getTime();
//            day = diff / nd;// 计算差多少天
//            hour = diff % nd / nh + day * 24;// 计算差多少小�?
//            min = diff % nd % nh / nm + day * 24 * 60;// 计算差多少分�?
//            sec = diff % nd % nh % nm / ns;// 计算差多少秒
            if (str.equalsIgnoreCase("d")) {
                return diff / nd;
            } else if (str.equalsIgnoreCase("h")) {
                return diff / nh;
            } else if (str.equalsIgnoreCase("m")) {
                return diff / nm;
            } else {
                return diff / ns;
            }
        } catch (Exception e) {
            e.printStackTrace();
            return 0L;
        }
    }

    public static boolean judgeTimeIsToday(LocalDateTime localDateTime) {
        LocalDateTime startTime = LocalDate.now().atTime(0, 0, 0);
        LocalDateTime endTime = LocalDate.now().atTime(23, 59, 59);
        //如果大于今天的开始日期，小于今天的结束日�?
        if ((localDateTime.isAfter(startTime) && localDateTime.isBefore(endTime)) ||
                localDateTime.equals(startTime) || localDateTime.equals(endTime)) {
            return true;
        }
        return false;
    }
    
	public static <K, T> T mapToGet(K key, Map<K, T> map) {
		T t = null;
		if (!ObjectUtils.isEmpty(key) && map != null && map.get(key) != null) {
			t = map.get(key);
		}
		return t;
	}

	public static <K, T, R> R mapToGet(K key, Map<K, T> map, Function<T, R> func) {
		R r = null;
		if (!ObjectUtils.isEmpty(key) && map != null && map.get(key) != null) {
			T t = map.get(key);
			r = func.apply(t);
		}
		return r;
	}

	public static <K, T, R> List<R> mapToGet(Collection<K> keyList, Map<K, T> map, Function<T, R> func) {
		List<R> list = new ArrayList<>();
		if (CollectionUtils.isNotEmpty(keyList)) {
			for (K key : keyList) {
				R r = mapToGet(key, map, func);
				if (r != null) {
					list.add(r);
				}
			}
		}
		return list;
	}

	public static <K, T> List<T> mapToGetList(K key, Map<K, List<T>> map) {
		List<T> list = null;
		if (!ObjectUtils.isEmpty(key) && map != null && map.get(key) != null) {
			list = map.get(key);
		}
		return list;
	}

	public static <K, T, R> List<R> mapToGetList(K key, Map<K, List<T>> map, Function<T, R> func) {
		List<R> list = null;
		if (!ObjectUtils.isEmpty(key) && map != null && map.get(key) != null) {
			list = map.get(key).stream().map(func).collect(Collectors.toList());
		}
		return list;
	}

    public static void main(String[] args) {

        LocalDateTime time1 = LocalDate.now().atTime(0, 0, 0);
        LocalDateTime time2 = LocalDate.now().atTime(0, 0, 1);
        LocalDateTime time3 = LocalDate.now().atTime(23, 59, 58);
        LocalDateTime time4 = LocalDate.now().atTime(23, 59, 59);

        System.out.println(LocalDateTime.now().until(time1, ChronoUnit.DAYS));
        System.out.println(LocalDateTime.now().until(time2, ChronoUnit.DAYS));
        System.out.println(LocalDateTime.now().until(time3, ChronoUnit.DAYS));
        System.out.println(LocalDateTime.now().until(time4, ChronoUnit.DAYS));
//
//        LocalDateTime startTime = LocalDate.now().atTime(0, 0, 0);
//        LocalDateTime endTime = LocalDate.now().atTime(23, 59, 59);
//
//        System.out.println(judgeTimeIsToday(time1));
//        System.out.println(judgeTimeIsToday(time2));
//        System.out.println(judgeTimeIsToday(time3));
//        System.out.println(judgeTimeIsToday(time4));
    }
}
