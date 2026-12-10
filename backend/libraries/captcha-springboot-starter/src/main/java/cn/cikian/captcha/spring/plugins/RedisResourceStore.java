package cn.cikian.captcha.spring.plugins;

import cn.cikian.captcha.common.constant.CommonConstant;
import cn.cikian.captcha.common.util.CollectionUtils;
import cn.cikian.captcha.resource.CrudResourceStore;
import cn.cikian.captcha.resource.ImageCaptchaResourceManager;
import cn.cikian.captcha.resource.common.model.dto.Resource;
import cn.cikian.captcha.resource.common.model.dto.ResourceMap;
import cn.cikian.crydis.service.Crydis;
import com.google.gson.Gson;
import lombok.Getter;
import lombok.Setter;
import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * <p>
 * 基于 Redis 的资源存储器（crydis 实现，无需宿主引入 spring-data-redis）
 * </p>
 *
 * <p>说明：</p>
 * <ul>
 *   <li>键扫描统一使用 {@code SCAN}（crydis 已废弃阻塞的 {@code KEYS}）；</li>
 *   <li>crydis 没有 {@code LREM}，删除列表中的单个元素采用
 *       {@code LRANGE → 过滤 → DEL → RPUSH} 的方式实现。资源池的增删属于低频运维操作，
 *       该实现不做原子保证，但不会丢数据（先读全量再整体写回）。</li>
 * </ul>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public class RedisResourceStore implements CrudResourceStore {

    @Getter
    @Setter
    private String resourcePrefix = "captcha:config:resource:";
    @Getter
    @Setter
    private String templatePrefix = "captcha:config:template:";
    private final Gson gson = new Gson();

    public RedisResourceStore() {
    }

    public String joinResourceKey(String type, String tag) {
        if (tag == null) {
            tag = CommonConstant.DEFAULT_TAG;
        }
        type = type.toUpperCase();
        return resourcePrefix + tag + ":" + type;
    }

    public String joinTemplateKey(String type, String tag) {
        if (tag == null) {
            tag = CommonConstant.DEFAULT_TAG;
        }
        type = type.toUpperCase();
        return templatePrefix + tag + ":" + type;
    }

    public List<Resource> getResources(String type, String tag) {
        String key = joinResourceKey(type, tag);
        List<String> range = listAll(key);
        if (range.isEmpty()) {
            return Collections.emptyList();
        }
        List<Resource> result = new ArrayList<>(range.size());
        for (String json : range) {
            result.add(gson.fromJson(json, Resource.class));
        }
        return result;
    }

    public List<ResourceMap> getTemplates(String type, String tag) {
        String key = joinTemplateKey(type, tag);
        List<String> range = listAll(key);
        if (range.isEmpty()) {
            return Collections.emptyList();
        }
        List<ResourceMap> result = new ArrayList<>(range.size());
        for (String json : range) {
            result.add(gson.fromJson(json, ResourceMap.class));
        }
        return result;
    }


    public void setResources(String type, String tag, List<Resource> resources) {
        String key = joinResourceKey(type, tag);
        if (listSize(key) > 0) {
            Crydis.delete(key);
        }
        for (Resource resource : resources) {
            addResource(type, resource);
        }
    }

    public void setTemplates(String type, String tag, List<ResourceMap> templates) {
        String key = joinTemplateKey(type, tag);
        if (listSize(key) > 0) {
            Crydis.delete(key);
        }
        for (ResourceMap template : templates) {
            addTemplate(type, template);
        }
    }


    @Override
    public void addResource(String type, Resource resource) {
        // 添加tag标签字典
        Crydis.rpush(joinResourceKey(type, resource.getTag()), gson.toJson(resource));
    }

    @Override
    public void addTemplate(String type, ResourceMap template) {
        // 添加tag标签字典
        Crydis.rpush(joinTemplateKey(type, template.getTag()), gson.toJson(template));
    }

    @Override
    public Resource deleteResource(String type, String id) {
        Set<String> keys = Crydis.scan(joinResourceKey(type, "*"));
        if (!CollectionUtils.isEmpty(keys)) {
            for (String key : keys) {
                for (String json : listAll(key)) {
                    Resource resource = gson.fromJson(json, Resource.class);
                    if (resource.getId().equals(id)) {
                        removeListValue(key, json);
                        return resource;
                    }
                }
            }
        }
        return null;
    }

    @Override
    public ResourceMap deleteTemplate(String type, String id) {
        Set<String> keys = Crydis.scan(joinTemplateKey(type, "*"));
        if (!CollectionUtils.isEmpty(keys)) {
            for (String key : keys) {
                for (String json : listAll(key)) {
                    ResourceMap resourceMap = gson.fromJson(json, ResourceMap.class);
                    if (resourceMap.getId().equals(id)) {
                        removeListValue(key, json);
                        return resourceMap;
                    }
                }
            }
        }
        return null;
    }

    @Override
    public List<Resource> listResourcesByTypeAndTag(String type, String tag) {
        if (StringUtils.isNotBlank(tag)) {
            return getResources(type, tag);
        }
        Set<String> keys = Crydis.scan(joinResourceKey(type, "*"));
        if (!CollectionUtils.isEmpty(keys)) {
            List<Resource> resources = new ArrayList<>();
            for (String key : keys) {
                for (String json : listAll(key)) {
                    resources.add(gson.fromJson(json, Resource.class));
                }
            }
            return resources;
        }
        return Collections.emptyList();
    }

    @Override
    public List<ResourceMap> listTemplatesByTypeAndTag(String type, String tag) {
        if (StringUtils.isNotBlank(tag)) {
            return getTemplates(type, tag);
        }
        Set<String> keys = Crydis.scan(joinTemplateKey(type, "*"));
        if (!CollectionUtils.isEmpty(keys)) {
            List<ResourceMap> templates = new ArrayList<>();
            for (String key : keys) {
                for (String json : listAll(key)) {
                    templates.add(gson.fromJson(json, ResourceMap.class));
                }
            }
            return templates;
        }
        return Collections.emptyList();
    }

    @Override
    public void init(ImageCaptchaResourceManager resourceManager) {

    }

    @Override
    public List<Resource> randomGetResourceByTypeAndTag(String type, String tag, Integer quantity) {
        String key = joinResourceKey(type, tag);
        long size = listSize(key);
        if (quantity > size) {
            throw new IllegalArgumentException("请求的资源数量超过可用资源总数");
        }

        Set<Long> indexes = new HashSet<>(quantity);
        while (indexes.size() < quantity) {
            indexes.add(ThreadLocalRandom.current().nextLong(size));
        }
        List<Resource> result = new ArrayList<>(quantity);
        for (Long index : indexes) {
            String resourceJson = Crydis.lindex(key, index);
            result.add(gson.fromJson(resourceJson, Resource.class));

        }
        return result;
    }

    @Override
    public List<ResourceMap> randomGetTemplateByTypeAndTag(String type, String tag, Integer quantity) {
        String key = joinTemplateKey(type, tag);
        long size = listSize(key);
        if (size < 1) {
            throw new IllegalStateException("随机获取模板错误，store中模板为空, type:" + type);
        }
        if (quantity > size) {
            throw new IllegalArgumentException("请求的模板数量超过可用模板总数");
        }

        Set<Long> indexes = new HashSet<>(quantity);
        while (indexes.size() < quantity) {
            indexes.add(ThreadLocalRandom.current().nextLong(size));
        }

        List<ResourceMap> result = new ArrayList<>(quantity);

        for (Long index : indexes) {
            String resourceJson = Crydis.lindex(key, index);
            result.add(gson.fromJson(resourceJson, ResourceMap.class));
        }
        return result;
    }

    @Override
    public void clearAllTemplates() {
        deleteByPattern(templatePrefix + "*");
    }

    @Override
    public void clearAllResources() {
        deleteByPattern(resourcePrefix + "*");
    }

    /**
     * 列表长度（key 不存在时为 0）。
     */
    private long listSize(String key) {
        Long size = Crydis.llen(key);
        return size == null ? 0L : size;
    }

    /**
     * 读取列表全部元素（key 不存在时返回空列表）。
     */
    private List<String> listAll(String key) {
        if (listSize(key) < 1) {
            return Collections.emptyList();
        }
        List<String> range = Crydis.lrange(key, 0, -1);
        return range == null ? Collections.<String>emptyList() : range;
    }

    /**
     * 删除列表中的一个元素：crydis 没有 LREM，先读全量、过滤后整体写回。
     */
    private void removeListValue(String key, String value) {
        List<String> values = new ArrayList<>(listAll(key));
        if (!values.remove(value)) {
            return;
        }
        Crydis.delete(key);
        if (!values.isEmpty()) {
            Crydis.rpush(key, values.toArray(new String[0]));
        }
    }

    private void deleteByPattern(String pattern) {
        Set<String> keys = Crydis.scan(pattern);
        if (!CollectionUtils.isEmpty(keys)) {
            Crydis.delete(keys.toArray(new String[0]));
        }
    }

}
