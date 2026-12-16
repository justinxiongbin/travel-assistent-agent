package com.yq.travel.framework.utils;

import com.fasterxml.jackson.annotation.JsonInclude.Include;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.xml.XmlMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.StringWriter;

public class XMLUtils {
	
	private static final Logger log = LoggerFactory.getLogger(XMLUtils.class);

    public static final ObjectMapper mapper = new XmlMapper().setDefaultUseWrapper(false).disable(
            DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    
    /**
     * 对象解析出xmlString
     */
    public static String objectToXmlString(Object data){
        StringWriter sw = new StringWriter();
        try {
			mapper.setSerializationInclusion(Include.NON_NULL).writeValue(sw, data);
			return sw.toString();
		} catch (Exception e) {
			log.info(e.getMessage(),e);
		} 
        return null;
    }
    
    /** 
     * 输出全部属�?
     */
    public synchronized static byte[] objectToAllXmlString(Object data){
        return objectToXml(Include.ALWAYS, data);
    }

    /** 
     * 输出全部属�?如果xml中存在，对象中没有，则自动忽略该属�?失败返回null 
     */
    public static <T> T xmlToObject(String xmlString, Class<T> beanType){
		try {
			T t = mapper.readValue(xmlString, beanType);
			return t;
		} catch (Exception e) {
			log.info(e.getMessage(),e);
		}
		return null;
    }

    private static <T> byte[] objectToXml(Include include, T object){
        try {
			return mapper.setSerializationInclusion(include).writerWithDefaultPrettyPrinter()
			    .writeValueAsBytes(object);
		} catch (Exception e) {
			log.info(e.getMessage(),e);
		}
		return null;
    }

}