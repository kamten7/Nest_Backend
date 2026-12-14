package com.nest.rag;

import com.nest.entity.rag.KnowledgeDocument;
import com.nest.rag.mapper.KnowledgeDocumentMapper;
import com.nest.rag.service.KnowledgeIngestionService;
import com.nest.rag.service.impl.KnowledgeAdminServiceImpl;
import com.nest.service.KnowledgeRetrievalService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 知识库文档变更后必须失效检索缓存，否则 5 分钟内仍会命中旧片段。 */
@ExtendWith(MockitoExtension.class)
class KnowledgeAdminCacheEvictTest {

    @Mock
    private KnowledgeDocumentMapper documentMapper;
    @Mock
    private KnowledgeIngestionService ingestionService;
    @Mock
    private KnowledgeRetrievalService retrievalService;

    private KnowledgeAdminServiceImpl adminService;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        ObjectProvider<KnowledgeRetrievalService> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(retrievalService);
        adminService = new KnowledgeAdminServiceImpl(documentMapper, ingestionService, provider);
    }

    @Test
    void ingestEvictsRetrievalCache() {
        when(ingestionService.ingest(anyString(), anyString(), any(), any(), anyString(), any(), anyString(), anyLong()))
                .thenReturn(KnowledgeDocument.builder().id(1L).title("t").build());

        adminService.ingest("t", "faq", null, null, "MARKDOWN", null, "content", 1L);

        verify(retrievalService).evictCache();
    }

    @Test
    void reindexEvictsRetrievalCache() {
        adminService.reindex(1L);

        verify(ingestionService).reindex(1L);
        verify(retrievalService).evictCache();
    }

    @Test
    void deleteEvictsRetrievalCache() {
        adminService.delete(1L);

        verify(ingestionService).delete(1L);
        verify(retrievalService).evictCache();
    }
}
