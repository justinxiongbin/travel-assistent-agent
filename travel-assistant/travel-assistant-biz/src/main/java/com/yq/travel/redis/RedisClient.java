package com.yq.travel.redis;


import com.yq.travel.framework.arch.contract.NoCacheDO;
import com.yq.travel.framework.utils.JsonUtils;
import lombok.RequiredArgsConstructor;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.SerializationUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Component;

import java.io.Serializable;
import java.util.*;
import java.util.concurrent.TimeUnit;

@SuppressWarnings("rawtypes")
@Component
@RequiredArgsConstructor
public class RedisClient {

    private final RedisTemplate<String, Object> redisTemplate;

//    @Autowired
//    @Qualifier("redisTemplate2")
//    private RedisTemplate<String, Object> redisTemplate2;

    public void set(String key, Object value) {
        if (value != null && value instanceof Collection) {
            if (CollectionUtils.isEmpty((Collection) value)) {
                redisTemplate.opsForValue().set(key, NoCacheDO.get());
            } else {
                redisTemplate.opsForValue().set(key, value);
            }
        } else {
            redisTemplate.opsForValue().set(key, Optional.ofNullable(value).orElse(NoCacheDO.get()));
        }
    }

    public void set(String key, Object value, long seconds) {
        if (value != null && value instanceof Collection) {
            if (CollectionUtils.isEmpty((Collection) value)) {
                redisTemplate.opsForValue().set(key, NoCacheDO.get(), seconds, TimeUnit.SECONDS);
            } else {
                redisTemplate.opsForValue().set(key, value, seconds, TimeUnit.SECONDS);
            }
        } else {
            redisTemplate.opsForValue().set(key, Optional.ofNullable(value).orElse(NoCacheDO.get()), seconds,
                    TimeUnit.SECONDS);
        }
    }

    public Object get(String key) {
        return Optional.ofNullable(redisTemplate.opsForValue().get(key)).orElse(NoCacheDO.get());
    }

    @SuppressWarnings("unchecked")
    public <T> T get(String key, Class<T> clazz) {
        Object o = get(key);
        if (o instanceof NoCacheDO) {
            return null;
        } else if (clazz.equals(o.getClass())) {
            return (T) o;
        } else {
            return JsonUtils.toObject(JsonUtils.toJson(o), clazz);
        }
    }

    public void remove(String key) {
        redisTemplate.delete(key);
    }

    public void batchRemove(String keyPattern) {
        redisTemplate.delete(redisTemplate.keys(keyPattern));
    }

    public boolean exists(String key) {
        return CollectionUtils.isNotEmpty(redisTemplate.keys(key));
    }

    public boolean refresh(String key, long seconds) {
        return redisTemplate.expire(key, seconds, TimeUnit.SECONDS);
    }

    private Boolean setNx(final byte[] key, final byte[] value, final long liveTime) {
        return redisTemplate.execute(new RedisCallback<Boolean>() {

            @Override
            public Boolean doInRedis(RedisConnection connection) throws DataAccessException {
                Boolean flag = connection.setNX(key, value);
                if (liveTime > 0) {
                    connection.expire(key, liveTime);
                }
                return flag;
            }
        });
    }

    public Boolean setNx(String key, Serializable value, long liveTime) {
        return setNx(key.getBytes(), SerializationUtils.serialize(value), liveTime);
    }

    public Boolean setNx(String key, Serializable value) {
        return setNx(key, value, 0L);
    }

    public Long increment(String key, long delta, long timeout, TimeUnit timeUnit) {
        Long sn = redisTemplate.opsForValue().increment(key, delta);
        redisTemplate.expire(key, timeout, timeUnit);
        return sn;
    }

    /**
     * map操作
     *
     * @param key
     * @param listValue
     */
    public void hListValue(String key, Object listValue) {
        redisTemplate.opsForList().rightPush(key, listValue);
    }

    public void hListValue(String key, List listValues) {
        redisTemplate.opsForList().rightPushAll(key, listValues);
    }

    public void hSetValue(String key, String hashKey, Object hashValue) {
        redisTemplate.opsForHash().put(key, hashKey, hashValue);
    }

    public void hSetValue(String key, Map values, long timeout) {
        redisTemplate.opsForHash().putAll(key, values);
        if (Objects.nonNull(timeout)) {
            redisTemplate.expire(key, timeout, TimeUnit.SECONDS);
        }
    }

    public void hDeleteValue(String key, Object... values) {
        redisTemplate.opsForHash().delete(key, values);
    }

    public Object hGetValue(String key, String hashKey) {
        return redisTemplate.opsForHash().get(key, hashKey);
    }

    public Map<Object, Object> hgetAll(String key) {
        return redisTemplate.opsForHash().entries(key);
    }

    /**
     * set集合的操作
     */

    public boolean sAdd(String key, Object... values) {
        if (redisTemplate.opsForSet().add(key, values) > 0) {
            return true;
        }
        return false;
    }

    public Set<Object> sMembers(String key) {
        return redisTemplate.opsForSet().members(key);
    }

    /**
     * 获取list缓存的内容
     *
     * @param key   键
     * @param start 开始
     * @param end   结束  0 到 -1代表所有值
     * @return
     */
    public List<Object> lGet(String key, long start, long end) {
        try {
            return redisTemplate.opsForList().range(key, start, end);
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    /**
     * 通过索引 获取list中的值
     *
     * @param key   键
     * @param index 索引  index>=0时， 0 表头，1 第二个元素，依次类推；index<0时，-1，表尾，-2倒数第二个元素，依次类推
     * @return
     */
    public Object lGetIndex(String key, long index) {
        try {
            return redisTemplate.opsForList().index(key, index);
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    /**
     * 将list放入缓存
     *
     * @param key   键
     * @param value 值
     * @return
     */
    public boolean lSet(String key, Object value) {
        try {
            redisTemplate.opsForList().rightPush(key, value);
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    /**
     * 将list放入缓存
     *
     * @param key   键
     * @param value 值
     * @param time  时间(秒)
     * @return
     */
    public boolean lSet(String key, Object value, long time) {
        try {
            redisTemplate.opsForList().rightPush(key, value);
            if (time > 0) {
                expire(key, time);
            }
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    /**
     * 将list放入缓存
     *
     * @param key   键
     * @param value 值
     * @return
     */
    public boolean lSetAll(String key, List value) {
        try {
            redisTemplate.opsForList().rightPushAll(key, value);
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    /**
     * 将list放入缓存
     *
     * @param key   键
     * @param value 值
     * @param time  时间(秒)
     * @return
     */
    public boolean lSet(String key, List<Object> value, long time) {
        try {
            redisTemplate.opsForList().rightPushAll(key, value);
            if (time > 0) {
                expire(key, time);
            }
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    /**
     * 根据索引修改list中的某条数据
     *
     * @param key   键
     * @param index 索引
     * @param value 值
     * @return
     */
    public boolean lUpdateIndex(String key, long index, Object value) {
        try {
            redisTemplate.opsForList().set(key, index, value);
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    /**
     * 移除N个值为value
     *
     * @param key   键
     * @param count 移除多少个
     * @param value 值
     * @return 移除的个数
     */
    public long lRemove(String key, long count, Object value) {
        try {
            Long remove = redisTemplate.opsForList().remove(key, count, value);
            return remove;
        } catch (Exception e) {
            e.printStackTrace();
            return 0;
        }
    }

    /**
     * 指定缓存失效时间
     *
     * @param key  键
     * @param time 时间(秒)
     * @return
     */
    public boolean expire(String key, long time) {
        try {
            if (time > 0) {
                redisTemplate.expire(key, time, TimeUnit.SECONDS);
            }
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    /**
     * @param key
     * @param value
     * @param expire 毫秒
     * @return
     */
    public Boolean setValueIfAbsent(String key, String value, long expire) {
        Boolean set = redisTemplate.opsForValue().setIfAbsent(key, value);
        if (set) {
            redisTemplate.expire(key, expire, TimeUnit.MILLISECONDS);
        }
        return set;
    }

    /** 以下部分以前是用的redisTemplate2--临时标记一下 **/
    /**
     * Sorted Set集合添加元素
     *
     * @param key   key
     * @param value value
     * @param score 分数
     * @return
     */
    public boolean zAdd(String key, Object value, Long score) {
        if (value != null && value instanceof Collection) {
            if (CollectionUtils.isEmpty((Collection) value)) {
                return Boolean.TRUE.equals(redisTemplate.opsForZSet().add(key, NoCacheDO.get(), score));
            } else {
                return Boolean.TRUE.equals(redisTemplate.opsForZSet().add(key, value, score));
            }
        } else {
            return Boolean.TRUE.equals(redisTemplate.opsForZSet().add(key, Optional.ofNullable(value).orElse(NoCacheDO.get()), score));
        }
    }

    /**
     * 获取Sorted Set集合的元素（按索引条件）
     *
     * @param key
     * @param start 索引最小值，从0开始
     * @param end   索引最大值
     * @return
     */
    public Set<Object> zRange(String key, Long start, Long end) {
        return redisTemplate.opsForZSet().range(key, start, end);
    }

    /**
     * 获取Sorted Set集合的元素（按分数条件，不翻页）
     *
     * @param key
     * @param min 最小可以传0
     * @param max
     * @return
     */
    public Set<Object> zRangeByScore(String key, double min, double max) {
        if (max <= 0) {
            max = Double.POSITIVE_INFINITY;
        }
        return redisTemplate.opsForZSet().rangeByScore(key, min, max);
    }

    /**
     * 获取Sorted Set集合的元素（按分数条件,翻页）
     *
     * @param key
     * @param min
     * @param max
     * @param offset
     * @param count
     * @return
     */
    public Set<Object> zRangeByScoreLimit(String key, Long min, Long max, Long offset, Long count) {
        return redisTemplate.opsForZSet().rangeByScore(key, min, max, offset, count);
    }

    /**
     * 获取Sorted Set集合的元素并带上分数（按分数条件,不翻页）
     *
     * @param key
     * @param min
     * @param max
     * @return
     */
    public Set<ZSetOperations.TypedTuple<Object>> zRangeByScoreWithScore(String key, double min, double max) {
        return redisTemplate.opsForZSet().rangeByScoreWithScores(key, min, max);
    }

    /**
     * 根据Score的条件删除Sorted Set集合中的元素
     *
     * @param key
     * @param min 分数最低值
     * @param max 分数最大值,包含max的分数值一起删除
     * @return
     */
    public Long zRemoveByScore(String key, double min, double max) {
        return redisTemplate.opsForZSet().removeRangeByScore(key, min, max);
    }

    public Long zRemove(String key, Object... values) {
        return redisTemplate.opsForZSet().remove(key, values);
    }


}
