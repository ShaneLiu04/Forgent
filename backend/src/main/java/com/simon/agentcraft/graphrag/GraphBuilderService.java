package com.simon.agentcraft.graphrag;

import com.simon.agentcraft.graphrag.entity.GraphEntity;
import com.simon.agentcraft.graphrag.entity.GraphRelation;
import com.simon.agentcraft.graphrag.repository.GraphEntityRepository;
import com.simon.agentcraft.graphrag.repository.GraphRelationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.neo4j.driver.Driver;
import org.neo4j.driver.Session;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 知识图谱构建服务
 * 从文档文本中提取实体和关系，构建知识图谱并写入 Neo4j
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GraphBuilderService {

    private final GraphEntityRepository graphEntityRepository;
    private final GraphRelationRepository graphRelationRepository;
    private final Driver neo4jDriver;

    @Value("${graphrag.entity.confidence.threshold:0.5}")
    private double entityConfidenceThreshold;

    @Value("${graphrag.relation.confidence.threshold:0.3}")
    private double relationConfidenceThreshold;

    // 正则提取模式
    private static final Pattern PHONE_PATTERN = Pattern.compile("(?<!\\d)1[3-9]\\d{9}(?!\\d)");
    private static final Pattern ID_CARD_PATTERN = Pattern.compile("\\d{17}[\\dXx]|\\d{15}");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}");
    private static final Pattern DATE_PATTERN = Pattern.compile("(?:\\d{4}[-/年])?(?:\\d{1,2}[-/月])?\\d{1,2}[日]?");
    private static final Pattern AMOUNT_PATTERN = Pattern.compile("(?:\\d+,?)*\\d+\\.?\\d*\\s*(?:元|万元|亿元|USD|CNY|美元|人民币)");
    private static final Pattern COMPANY_PATTERN = Pattern.compile("[^，。！？；：、\\s]{2,20}(?:公司|集团|企业|有限公司|股份有限公司|研究院|研究所|大学|学院|银行|医院)");
    private static final Pattern PERSON_NAME_PATTERN = Pattern.compile("(?:[赵钱孙李周吴郑王冯陈褚卫蒋沈韩杨朱秦尤许何吕施张孔曹严华金魏陶姜戚谢邹喻柏水窦章云苏潘葛奚范彭郎鲁韦昌马苗凤花方俞任袁柳酆鲍史唐费廉岑薛雷贺倪汤滕殷罗毕郝邬安常乐于时傅皮卞齐康伍余元卜顾孟平黄和穆萧尹姚邵湛汪祁毛禹狄米贝明臧计伏成戴谈宋茅庞熊纪舒屈项祝董梁杜阮蓝闵席季麻强贾路娄危江童颜郭梅盛林刁钟徐邱骆高夏蔡田樊胡凌霍虞万支柯昝管卢莫经房裘缪干解应宗丁宣贲邓郁单杭洪包诸左石崔吉钮龚][^，。！？；：、\\s]{1,3})");

    // 地点关键词
    private static final Set<String> LOCATION_KEYWORDS = Set.of(
            "省", "市", "区", "县", "镇", "乡", "村", "街道", "路", "街", "大道", "广场", "机场", "车站", "港口",
            "北京", "上海", "广州", "深圳", "杭州", "南京", "成都", "武汉", "西安", "重庆", "天津", "苏州", "宁波",
            "中国", "美国", "日本", "韩国", "德国", "法国", "英国", "意大利", "俄罗斯", "印度", "巴西", "加拿大", "澳大利亚"
    );

    // 事件关键词
    private static final Set<String> EVENT_KEYWORDS = Set.of(
            "会议", "峰会", "论坛", "展会", "博览会", "发布会", "签约仪式", "启动仪式", "开幕式", "闭幕式",
            "年会", "庆典", "活动", "赛事", "比赛", "选举", "投票", "罢工", "抗议", "游行", "事故", "灾难",
            "地震", "洪水", "台风", "疫情", "战争", "冲突", "谈判", "协议", "条约", "改革", "革命"
    );

    // 产品关键词
    private static final Set<String> PRODUCT_KEYWORDS = Set.of(
            "手机", "电脑", "笔记本", "平板", "手表", "耳机", "相机", "电视", "冰箱", "空调", "洗衣机",
            "汽车", "电动车", "自行车", "芯片", "处理器", "显卡", "内存", "硬盘", "电池", "屏幕", "软件",
            "系统", "平台", "应用", "APP", "小程序", "服务", "解决方案", "产品", "型号", "版本"
    );

    // 关系模板
    private static final List<RelationTemplate> RELATION_TEMPLATES = List.of(
            new RelationTemplate(Pattern.compile("([^，。！？；：、]{2,20})是([^，。！？；：、]{2,20})的([^，。！？；：、]{2,20})"), GraphRelation.RelationType.BELONGS_TO, 1, 2),
            new RelationTemplate(Pattern.compile("([^，。！？；：、]{2,20})在([^，。！？；：、]{2,20})"), GraphRelation.RelationType.LOCATED_IN, 1, 2),
            new RelationTemplate(Pattern.compile("([^，。！？；：、]{2,20})属于([^，。！？；：、]{2,20})"), GraphRelation.RelationType.BELONGS_TO, 1, 2),
            new RelationTemplate(Pattern.compile("([^，。！？；：、]{2,20})加入([^，。！？；：、]{2,20})"), GraphRelation.RelationType.WORKS_AT, 1, 2),
            new RelationTemplate(Pattern.compile("([^，。！？；：、]{2,20})包含([^，。！？；：、]{2,20})"), GraphRelation.RelationType.HAS_PART, 1, 2),
            new RelationTemplate(Pattern.compile("([^，。！？；：、]{2,20})导致([^，。！？；：、]{2,20})"), GraphRelation.RelationType.CAUSES, 1, 2),
            new RelationTemplate(Pattern.compile("([^，。！？；：、]{2,20})是([^，。！？；：、]{2,20})"), GraphRelation.RelationType.IS_A, 1, 2),
            new RelationTemplate(Pattern.compile("([^，。！？；：、]{2,20})与([^，。！？；：、]{2,20})有关"), GraphRelation.RelationType.RELATED_TO, 1, 2)
    );

    /**
     * 从文档文本构建知识图谱
     *
     * @param kbId 知识库ID
     * @param text 文档文本
     */
    @Transactional
    public void buildGraphFromDocument(Long kbId, String text) {
        if (text == null || text.isBlank()) {
            log.warn("[GraphBuilder] 文档文本为空，跳过知识图谱构建: kbId={}", kbId);
            return;
        }

        log.info("[GraphBuilder] 开始从文档构建知识图谱: kbId={}, textLength={}", kbId, text.length());

        // 1. 提取实体
        List<ExtractedEntity> entities = extractEntities(text);
        log.info("[GraphBuilder] 提取实体数量: {}", entities.size());

        // 2. 实体去重并写入 Neo4j
        Map<String, GraphEntity> entityMap = persistEntities(entities, kbId);
        log.info("[GraphBuilder] 持久化实体数量: {}", entityMap.size());

        // 3. 提取关系
        List<ExtractedRelation> relations = extractRelations(text, entityMap);
        log.info("[GraphBuilder] 提取关系数量: {}", relations.size());

        // 4. 写入关系
        persistRelations(relations, kbId);

        log.info("[GraphBuilder] 知识图谱构建完成: kbId={}", kbId);
    }

    /**
     * 使用 Cypher 批量写入实体（性能优化）
     */
    private Map<String, GraphEntity> persistEntities(List<ExtractedEntity> entities, Long kbId) {
        Map<String, GraphEntity> map = new HashMap<>();

        try (Session session = neo4jDriver.session()) {
            for (ExtractedEntity ee : entities) {
                if (ee.confidence < entityConfidenceThreshold) {
                    continue;
                }

                // 使用 MERGE 避免重复
                String cypher = """
                        MERGE (e:Entity {name: $name, type: $type})
                        ON CREATE SET e.confidence = $confidence, e.kbId = $kbId, e.createdAt = datetime()
                        ON MATCH SET e.confidence = CASE WHEN e.confidence < $confidence THEN $confidence ELSE e.confidence END,
                                     e.occurrence = coalesce(e.occurrence, 0) + 1
                        RETURN e
                        """;

                var result = session.run(cypher, Map.of(
                        "name", ee.name,
                        "type", ee.type.name(),
                        "confidence", ee.confidence,
                        "kbId", kbId
                ));

                if (result.hasNext()) {
                    var record = result.next();
                    var node = record.get("e").asNode();
                    GraphEntity ge = new GraphEntity();
                    ge.setId(node.id()); // 使用 Neo4j 内部节点 ID
                    ge.setName(ee.name);
                    ge.setType(ee.type);
                    Map<String, Object> props = new HashMap<>();
                    props.put("kbId", kbId);
                    props.put("confidence", ee.confidence);
                    ge.setProperties(props);
                    map.put(ee.name, ge);
                }
            }
        }

        return map;
    }

    private void persistRelations(List<ExtractedRelation> relations, Long kbId) {
        try (Session session = neo4jDriver.session()) {
            for (ExtractedRelation er : relations) {
                if (er.confidence < relationConfidenceThreshold) {
                    continue;
                }

                String cypher = """
                        MATCH (a:Entity {name: $sourceName})
                        MATCH (b:Entity {name: $targetName})
                        MERGE (a)-[r:%s]->(b)
                        ON CREATE SET r.confidence = $confidence, r.kbId = $kbId, r.createdAt = datetime()
                        ON MATCH SET r.confidence = CASE WHEN r.confidence < $confidence THEN $confidence ELSE r.confidence END,
                                     r.occurrence = coalesce(r.occurrence, 0) + 1
                        """.formatted(er.type.name());

                session.run(cypher, Map.of(
                        "sourceName", er.sourceName,
                        "targetName", er.targetName,
                        "confidence", er.confidence,
                        "kbId", kbId
                ));
            }
        }
    }

    /**
     * 提取实体
     */
    List<ExtractedEntity> extractEntities(String text) {
        Set<ExtractedEntity> entities = new HashSet<>();

        // 1. 正则提取
        extractByRegex(text, entities);

        // 2. 基于规则提取
        extractByRules(text, entities);

        // 3. 基于关键词提取
        extractByKeywords(text, entities);

        return new ArrayList<>(entities);
    }

    private void extractByRegex(String text, Set<ExtractedEntity> entities) {
        // 手机号
        Matcher phoneMatcher = PHONE_PATTERN.matcher(text);
        while (phoneMatcher.find()) {
            entities.add(new ExtractedEntity(phoneMatcher.group(), GraphEntity.EntityType.PERSON, 0.9));
        }

        // 身份证号
        Matcher idMatcher = ID_CARD_PATTERN.matcher(text);
        while (idMatcher.find()) {
            entities.add(new ExtractedEntity(idMatcher.group(), GraphEntity.EntityType.PERSON, 0.9));
        }

        // 邮箱
        Matcher emailMatcher = EMAIL_PATTERN.matcher(text);
        while (emailMatcher.find()) {
            entities.add(new ExtractedEntity(emailMatcher.group(), GraphEntity.EntityType.PERSON, 0.85));
        }

        // 日期
        Matcher dateMatcher = DATE_PATTERN.matcher(text);
        while (dateMatcher.find()) {
            entities.add(new ExtractedEntity(dateMatcher.group(), GraphEntity.EntityType.EVENT, 0.7));
        }

        // 金额
        Matcher amountMatcher = AMOUNT_PATTERN.matcher(text);
        while (amountMatcher.find()) {
            entities.add(new ExtractedEntity(amountMatcher.group(), GraphEntity.EntityType.CONCEPT, 0.7));
        }
    }

    private void extractByRules(String text, Set<ExtractedEntity> entities) {
        // 公司名
        Matcher companyMatcher = COMPANY_PATTERN.matcher(text);
        while (companyMatcher.find()) {
            String name = companyMatcher.group().trim();
            if (name.length() >= 4 && name.length() <= 30) {
                entities.add(new ExtractedEntity(name, GraphEntity.EntityType.ORGANIZATION, 0.85));
            }
        }

        // 人名（姓氏 + 2-3 字）
        Matcher personMatcher = PERSON_NAME_PATTERN.matcher(text);
        while (personMatcher.find()) {
            String name = personMatcher.group().trim();
            if (name.length() >= 2 && name.length() <= 4) {
                entities.add(new ExtractedEntity(name, GraphEntity.EntityType.PERSON, 0.6));
            }
        }
    }

    private void extractByKeywords(String text, Set<ExtractedEntity> entities) {
        // 地点
        for (String loc : LOCATION_KEYWORDS) {
            if (text.contains(loc)) {
                // 提取上下文中的地点短语
                int idx = text.indexOf(loc);
                int start = Math.max(0, idx - 10);
                int end = Math.min(text.length(), idx + loc.length() + 10);
                String context = text.substring(start, end).trim();
                entities.add(new ExtractedEntity(context, GraphEntity.EntityType.LOCATION, 0.5));
            }
        }

        // 事件
        for (String evt : EVENT_KEYWORDS) {
            if (text.contains(evt)) {
                int idx = text.indexOf(evt);
                int start = Math.max(0, idx - 15);
                int end = Math.min(text.length(), idx + evt.length() + 15);
                String context = text.substring(start, end).trim();
                entities.add(new ExtractedEntity(context, GraphEntity.EntityType.EVENT, 0.5));
            }
        }

        // 产品
        for (String prod : PRODUCT_KEYWORDS) {
            if (text.contains(prod)) {
                int idx = text.indexOf(prod);
                int start = Math.max(0, idx - 10);
                int end = Math.min(text.length(), idx + prod.length() + 10);
                String context = text.substring(start, end).trim();
                entities.add(new ExtractedEntity(context, GraphEntity.EntityType.PRODUCT, 0.5));
            }
        }
    }

    /**
     * 提取关系
     */
    List<ExtractedRelation> extractRelations(String text, Map<String, GraphEntity> entityMap) {
        Set<ExtractedRelation> relations = new HashSet<>();
        List<String> sentences = splitIntoSentences(text);

        // 1. 基于共现（同一句话中的实体）
        for (String sentence : sentences) {
            List<String> foundEntities = new ArrayList<>();
            for (String name : entityMap.keySet()) {
                if (sentence.contains(name)) {
                    foundEntities.add(name);
                }
            }
            if (foundEntities.size() >= 2) {
                for (int i = 0; i < foundEntities.size(); i++) {
                    for (int j = i + 1; j < foundEntities.size(); j++) {
                        relations.add(new ExtractedRelation(
                                foundEntities.get(i),
                                foundEntities.get(j),
                                GraphRelation.RelationType.RELATED_TO,
                                0.4
                        ));
                    }
                }
            }
        }

        // 2. 基于模板匹配
        for (RelationTemplate template : RELATION_TEMPLATES) {
            Matcher matcher = template.pattern.matcher(text);
            while (matcher.find()) {
                String source = matcher.group(template.sourceGroup).trim();
                String target = matcher.group(template.targetGroup).trim();
                if (entityMap.containsKey(source) && entityMap.containsKey(target)) {
                    relations.add(new ExtractedRelation(source, target, template.type, 0.7));
                }
            }
        }

        return new ArrayList<>(relations);
    }

    private List<String> splitIntoSentences(String text) {
        return Arrays.stream(text.split("[。！？\\n]"))
                .filter(s -> !s.isBlank())
                .collect(Collectors.toList());
    }

    // ============ 内部类 ============

    record ExtractedEntity(String name, GraphEntity.EntityType type, double confidence) {
        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof ExtractedEntity)) return false;
            ExtractedEntity that = (ExtractedEntity) o;
            return name.equals(that.name);
        }

        @Override
        public int hashCode() {
            return name.hashCode();
        }
    }

    record ExtractedRelation(String sourceName, String targetName, GraphRelation.RelationType type, double confidence) {
        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof ExtractedRelation)) return false;
            ExtractedRelation that = (ExtractedRelation) o;
            return sourceName.equals(that.sourceName) && targetName.equals(that.targetName) && type == that.type;
        }

        @Override
        public int hashCode() {
            return Objects.hash(sourceName, targetName, type);
        }
    }

    record RelationTemplate(Pattern pattern, GraphRelation.RelationType type, int sourceGroup, int targetGroup) {}
}
