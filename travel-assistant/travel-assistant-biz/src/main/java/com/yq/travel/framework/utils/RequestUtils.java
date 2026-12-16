package com.yq.travel.framework.utils;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.apache.commons.lang3.StringUtils;
import org.springframework.util.Assert;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class RequestUtils {

    private static Pattern pattern = Pattern
            .compile("([1-9]\\d?|1\\d{2}|2[01]\\d|22[0-3])\\."
                    + "(1\\d{1,2}|2[0-4]\\d|25[0-5]|\\d{1,2})\\."
                    + "(1\\d{1,2}|2[0-4]\\d|25[0-5]|\\d{1,2})\\."
                    + "(1\\d{1,2}|2[0-4]\\d|25[0-5]|\\d{1,2})");

    public static HttpServletRequest getCurrentRequest() {
        RequestAttributes requestAttributes = RequestContextHolder.getRequestAttributes();
        Assert.state(requestAttributes != null, "Could not find current request via RequestContextHolder");
        Assert.isInstanceOf(ServletRequestAttributes.class, requestAttributes);
        HttpServletRequest servletRequest = ((ServletRequestAttributes) requestAttributes).getRequest();
        Assert.state(servletRequest != null, "Could not find current HttpServletRequest");
        return servletRequest;
    }

    public static HttpServletResponse getCurrentResponse() {
        RequestAttributes requestAttributes = RequestContextHolder.getRequestAttributes();
        Assert.state(requestAttributes != null, "Could not find current request via RequestContextHolder");
        Assert.isInstanceOf(ServletRequestAttributes.class, requestAttributes);
        HttpServletResponse servletResponse = ((ServletRequestAttributes) requestAttributes).getResponse();
        Assert.state(servletResponse != null, "Could not find current HttpServletResponse");
        return servletResponse;
    }

    public static String getClientIp() {
        HttpServletRequest request = getCurrentRequest();
        String ipAddress = request.getHeader("x-forwarded-for");
        if (StringUtils.isBlank(ipAddress) || "unknown".equalsIgnoreCase(ipAddress)) {
            ipAddress = request.getHeader("Proxy-Client-IP");
        }
        if (StringUtils.isBlank(ipAddress) || "unknown".equalsIgnoreCase(ipAddress)) {
            ipAddress = request.getHeader("WL-Proxy-Client-IP");
        }
        if (StringUtils.isBlank(ipAddress) || "unknown".equalsIgnoreCase(ipAddress)) {
            ipAddress = request.getRemoteAddr();
            if (ipAddress.equals("127.0.0.1") || ipAddress.equals("0:0:0:0:0:0:0:1")) {
                // 根据网卡取本机配置的IP
                InetAddress inet = null;
                try {
                    inet = InetAddress.getLocalHost();
                } catch (UnknownHostException e) {
                    e.printStackTrace();
                }
                ipAddress = inet.getHostAddress();
            }
        }
        // 对于通过多个代理的情况，第一个IP为客户端真实IP,多个IP按照','分割
        if (StringUtils.isNotBlank(ipAddress) && ipAddress.indexOf(",") > 0) {
            ipAddress = ipAddress.split(",")[0];
        }
        return ipAddress;
    }

    public static String getUserAgent() {
        HttpServletRequest request = getCurrentRequest();
        return request.getHeader("User-Agent");
    }

    public static HttpSession getSession() {
        return getCurrentRequest().getSession();
    }

    public static boolean innerIP(String ip) {
        if (ip.equals("0:0:0:0:0:0:0:1")) {
            return true;
        }
        Pattern reg = Pattern.compile("^(127\\.0\\.0\\.1)|(localhost)|(10\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3})|(172\\.((1[6-9])|(2\\d)|(3[01]))\\.\\d{1,3}\\.\\d{1,3})|(192\\.168\\.\\d{1,3}\\.\\d{1,3})$");
        Matcher match = reg.matcher(ip);
        return match.find();
    }

    public static String getHostIp() {
        try {
            return InetAddress.getLocalHost().getHostAddress();
        } catch (UnknownHostException e) {
        }
        return "127.0.0.1";
    }

    public static String getHostName() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (UnknownHostException e) {
        }
        return "未知";
    }

    private static boolean checkIp(String ip, Set<String> ipList) {
        if (ipList.isEmpty() || ipList.contains(ip)) {
            return true;
        } else {
            for (String allow : ipList) {
                if (allow.indexOf("-") > -1) {
                    String[] from = allow.split("-")[0].split("\\.");
                    String[] end = allow.split("-")[1].split("\\.");
                    String[] tag = ip.split("\\.");

                    // 对IP从左到右进行逐段匹配
                    boolean check = true;
                    for (int i = 0; i < 4; i++) {
                        int s = Integer.valueOf(from[i]);
                        int t = Integer.valueOf(tag[i]);
                        int e = Integer.valueOf(end[i]);
                        if (!(s <= t && t <= e)) {
                            check = false;
                            break;
                        }
                    }
                    if (check) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static Set<String> getAvaliIpList(List<String> allowIpList) {
        Set<String> ipList = new HashSet<String>();
        for (String allow : allowIpList) {
            if (allow.indexOf("*") > -1) {
                String[] ips = allow.split("\\.");
                String[] from = new String[]{"0", "0", "0", "0"};
                String[] end = new String[]{"255", "255", "255", "255"};
                List<String> tem = new ArrayList<String>();
                for (int i = 0; i < ips.length; i++)
                    if (ips[i].indexOf("*") > -1) {
                        //todo 直接用等于，不能正确获取类似192.168.**.*这种格式的ip�?
                        tem = complete(ips[i]);
                        from[i] = null;
                        end[i] = null;
                    } else {
                        from[i] = ips[i];
                        end[i] = ips[i];
                    }

                StringBuffer fromIP = new StringBuffer();
                StringBuffer endIP = new StringBuffer();
                for (int i = 0; i < 4; i++)
                    if (from[i] != null) {
                        fromIP.append(from[i]).append(".");
                        endIP.append(end[i]).append(".");
                    } else {
                        fromIP.append("[*].");
                        endIP.append("[*].");
                    }
                fromIP.deleteCharAt(fromIP.length() - 1);
                endIP.deleteCharAt(endIP.length() - 1);

                for (String s : tem) {
                    String ip = fromIP.toString().replace("[*]",
                            s.split(";")[0])
                            + "-"
                            + endIP.toString().replace("[*]", s.split(";")[1]);
                    if (validate(ip)) {
                        ipList.add(ip);
                    }
                }
            } else if (allow.indexOf("/") > -1) {
                // �?的IP段转�?的IP�?
                String[] split = allow.split("/");
                String startIp = split[0];
                String endIp = startIp.substring(0, startIp.lastIndexOf(".") + 1) + split[1];
                String formatIpRanger = startIp + "-" + endIp;
                if (validate(formatIpRanger)) {
                    ipList.add(formatIpRanger);
                }
            } else {
                if (validate(allow)) {
                    ipList.add(allow);
                }
            }
        }
        return ipList;
    }

    private static List<String> complete(String arg) {
        List<String> com = new ArrayList<String>();
        if (arg.length() == 1) {
            com.add("0;255");
        } else if (arg.length() == 2) {
            String s1 = complete(arg, 1);
            if (s1 != null)
                com.add(s1);
            String s2 = complete(arg, 2);
            if (s2 != null)
                com.add(s2);
        } else {
            String s1 = complete(arg, 1);
            if (s1 != null)
                com.add(s1);
        }
        return com;
    }

    private static String complete(String arg, int length) {
        String from = "";
        String end = "";
        if (length == 1) {
            from = arg.replace("*", "0");
            end = arg.replace("*", "9");
        } else {
            from = arg.replace("*", "00");
            end = arg.replace("*", "99");
        }
        if (Integer.valueOf(from) > 255)
            return null;
        if (Integer.valueOf(end) > 255)
            end = "255";
        return from + ";" + end;
    }

    /**
     * 在添加至白名单时进行格式校验
     *
     * @param ip
     * @return
     */
    public static boolean validate(String ip) {
        if (ip.indexOf("-") > -1) {
            for (String s : ip.split("-")) {
                if (!pattern.matcher(s).matches()) {
                    return false;
                }
            }
        }
        if (ip.indexOf("/") > -1) {
            String[] split = ip.split("/");
            String startIp = split[0];
            String forth = startIp.substring(0, startIp.lastIndexOf(".") + 1) + split[1];
            if (!pattern.matcher(startIp).matches()) {
                return false;
            }
            if (!pattern.matcher(forth).matches()) {
                return false;
            }
        }
        return true;
    }

    public static boolean checkLoginIP(String ip, List<String> ipWhiteConfig) {
        Set<String> ipList = getAvaliIpList(ipWhiteConfig);
        return checkIp(ip, ipList);
    }

//    public static void main(String[] args) {
//        String ipWhilte = "192.168.1.1,"                 //设置单个IP的白名单
//                + "192.168.*.2,"                  //设置ip通配�?对一个ip段进行匹�?
//                + "172.13.*.*,"
//                + "192.168.3.17-192.168.3.38," //设置一个IP范围
//                + "172.12.12.1/24";     //设置一个IP范围
//        System.out.println("----------验证单IP------------");
//        System.out.println(checkLoginIP("192.168.2.2", ipWhilte));  // 已验�?
//        System.out.println("----------验证第三�? 192.168.*.2------------");
//        System.out.println(checkLoginIP("192.168.1.2", ipWhilte));  //  已验�?
//
//        System.out.println("----------验证IP范围 192.168.3.17-192.168.3.38 ------------");
//        System.out.println(checkLoginIP("192.168.3.16", ipWhilte)); //  已验�?
//        System.out.println(checkLoginIP("192.168.3.17", ipWhilte)); //  已验�?
//        System.out.println(checkLoginIP("192.168.3.18", ipWhilte)); //  已验�?
//        System.out.println(checkLoginIP("192.168.3.38", ipWhilte)); //  已验�?
//
//        System.out.println("----------验证IP范围 172.12.12.1/24 ------------");
//        System.out.println(checkLoginIP("172.12.12.1", ipWhilte));   //  已验�?
//        System.out.println(checkLoginIP("172.12.12.2", ipWhilte));   //  已验�?
//        System.out.println(checkLoginIP("172.12.12.24", ipWhilte));  //  已验�?
//        System.out.println(checkLoginIP("172.12.12.25", ipWhilte));  //  已验�?
//
//        System.out.println("----------验证IP范围 172.13.*.* ------------");
//        System.out.println(checkLoginIP("172.13.1.2", ipWhilte));  //  已验�?
//        System.out.println(checkLoginIP("172.14.1.2", ipWhilte));  //  已验�?
//    }

//    public static void main(String[] args) {
//        System.out.println(validate("192.168.1.1"));
//        System.out.println(validate("117.50.178.214"));
//        System.out.println(validate("192.168.*.2"));
//        System.out.println(validate("117.50.178.214-117.50.178.220"));
//        System.out.println(validate("117.50.178.214~117.50.178.220"));
//    }


//    public static void main(String[] args) {
//        String ipWhilte = "172.12.12.1/24";     //设置一个IP范围
//
//        System.out.println("----------验证IP范围 172.12.12.1/24 ------------");
//        System.out.println(checkLoginIP("172.12.12.1", ipWhilte));  //
//        System.out.println(checkLoginIP("172.12.12.2", ipWhilte));
//        System.out.println(checkLoginIP("172.12.12.24", ipWhilte));
//        System.out.println(checkLoginIP("172.12.12.25", ipWhilte));
//
//    }

}
