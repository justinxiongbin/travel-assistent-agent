package com.yq.travel.framework.utils;

/**
 * @author xiongbin
 * @version 1.0.0
 * @time 2023�?7�?9�?16:18:25
 * @describe TODO
 */
public class IPValidator {


    /**
     * 验证IP或IP段，是否符合规范
     *
     * @param ipAddress
     * @return
     */
    public static boolean isValidIpAddress(String ipAddress) {
        String ipPattern = "^((25[0-5]|2[0-4][0-9]|1[0-9]{2}|[1-9]?[0-9])\\.){3}(25[0-5]|2[0-4][0-9]|1[0-9]{2}|[1-9]?[0-9])$";
        String cidrPattern = "^((25[0-5]|2[0-4][0-9]|1[0-9]{2}|[1-9]?[0-9])\\.){3}(25[0-5]|2[0-4][0-9]|1[0-9]{2}|[1-9]?[0-9])\\/([0-9]|[1-2][0-9]|3[0-2])$";
        String rangePattern = "^((25[0-5]|2[0-4][0-9]|1[0-9]{2}|[1-9]?[0-9])\\.){3}(25[0-5]|2[0-4][0-9]|1[0-9]{2}|[1-9]?[0-9])-((25[0-5]|2[0-4][0-9]|1[0-9]{2}|[1-9]?[0-9])\\.){3}(25[0-5]|2[0-4][0-9]|1[0-9]{2}|[1-9]?[0-9])$";
        String wildcardPattern = "^((25[0-5]|2[0-4][0-9]|1[0-9]{2}|[1-9]?[0-9])\\.){2}((25[0-5]|2[0-4][0-9]|1[0-9]{2}|[1-9]?[0-9])|\\*)\\.((25[0-5]|2[0-4][0-9]|1[0-9]{2}|[1-9]?[0-9])|\\*)$";

        return ipAddress.matches(ipPattern) || ipAddress.matches(cidrPattern)
                || ipAddress.matches(rangePattern) || ipAddress.matches(wildcardPattern);
    }

//    public static void main(String[] args) {
//        System.out.println("--------------验证为true�?--------------");
//        System.out.println(isValidIpAddress("192.168.1.1/24"));
//        System.out.println(isValidIpAddress("192.168.1.1"));
//        System.out.println(isValidIpAddress("172.168.1.1-172.168.1.100"));
//        System.out.println(isValidIpAddress("192.168.1.*"));
//        System.out.println(isValidIpAddress("192.168.*.1"));
//        System.out.println(isValidIpAddress("192.168.*.*"));
//        System.out.println("--------------验证为false�?--------------");
//        System.out.println(isValidIpAddress("192.*.*.*"));
//        System.out.println(isValidIpAddress("*.*.*.*"));
//        System.out.println(isValidIpAddress("255.257.211.21"));
//    }
}
