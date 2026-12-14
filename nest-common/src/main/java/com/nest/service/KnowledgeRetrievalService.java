package com.nest.service;

import com.nest.vo.rag.RetrievedChunkVO;

import java.util.List;

public interface KnowledgeRetrievalService {

    List<RetrievedChunkVO> retrieve(String query, String city, String category, int topK);

    /** 清空检索结果缓存；知识库文档新增、重建或删除后调用，避免继续命中旧结果。 */
    void evictCache();
}
