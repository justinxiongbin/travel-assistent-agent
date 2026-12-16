package com.yq.travel.framework.utils;

import org.apache.commons.io.FilenameUtils;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.util.Arrays;
import java.util.UUID;

public class FileUtil {
	
	private static Logger log = LoggerFactory.getLogger(FileUtil.class);
	
	public static final String[] NEED_SUFFIXS = {"jpg", "jpeg", "png", "gif", "mp4", "doc", "docx", "txt", "xls", "xlsx"};
	
	public static String uploadFile(MultipartFile file, String path){
		String result = "";
		try {
			if(file != null){
				String name = newFileName(file.getOriginalFilename());
				boolean need = isNeed(name);
				if(need) {
					file.transferTo(new File(path, name));
					result = path + name;
				}
			}
		} catch (Exception e) {
			log.info(e.getMessage(),e);
		} 
		return result;
	}
	
	public static void deleteFile(String fileName, String path) {
		File dir = new File(path, fileName);
		deleteDir(dir);
	}
	
    public static boolean deleteDir(File dir) {
        if (dir.isDirectory()) {
            String[] children = dir.list();
            for (int i = 0; i < children.length; i++) {
                boolean success = deleteDir(new File(dir, children[i]));
                if (!success) {
                    return false;
                }
            }
        }
        return dir.delete();
    }
    
    /**
     * 删除目录，返回删除的文件�?
     *
     * @param rootPath 待删除的目录
     * @param fileNum 已删除的文件个数
     * @return 已删除的文件个数
     */
    public static int deleteFiles(String rootPath, int fileNum) {
        File file = new File(rootPath);
        if (!file.exists()) {
            return -1;
        }
        if (file.isDirectory()) {
            File[] sonFiles = file.listFiles();
            if (sonFiles != null && sonFiles.length > 0) {
                for (File sonFile : sonFiles) {
                    if (sonFile.isDirectory()) {
                        fileNum = deleteFiles(sonFile.getAbsolutePath(), fileNum);
                    } else {
                        sonFile.delete();
                        fileNum++;
                    }
                }
            }
        } else {
            file.delete();
        }
        return fileNum;
    }
	
    /**
     * 获取文件名称的后缀
     * @param fileName 文件名称
     * @return 
     */
	private static String getFileExt(String fileName) {
		return FilenameUtils.getExtension(fileName);
	}
	
	/**
	 * 得到新的文件名称 
	 * @param fileName 原文件名�?
	 * @return
	 */
	private static String newFileName(String fileName) {
		String ext = getFileExt(fileName);
        return UUID.randomUUID().toString() + "." + ext;
	}
	
	/**
	 * 判断当前文件的后缀
	 * @param fileName 文件名称
	 * @return
	 */
    public static boolean isNeed(String fileName) {
    	String ext = getFileExt(fileName);
        return !StringUtils.isEmpty(ext) && Arrays.asList(NEED_SUFFIXS).contains(ext.toLowerCase());
    }
    
    public static boolean isNeedList(MultipartFile[] uploadFiles) {
		Boolean svg = true;
    	for (MultipartFile multipartFile : uploadFiles) {
    		String ext = getFileExt(multipartFile.getOriginalFilename());
    		if(StringUtils.isEmpty(ext) || !Arrays.asList(NEED_SUFFIXS).contains(ext.toLowerCase())) {
    			svg = false;
    			break;
    		}
		}
    	return svg;
    }
    
}