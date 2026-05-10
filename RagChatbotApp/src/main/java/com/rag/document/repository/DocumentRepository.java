package com.rag.document.repository;

import com.rag.document.entity.DocumentEntity;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory document metadata store.
 */
@Repository
public class DocumentRepository {

    private final Map<String, DocumentEntity> store = new ConcurrentHashMap<>();

    public void save(DocumentEntity doc) {
        store.put(doc.getId(), doc);
    }

    public Optional<DocumentEntity> findById(String id) {
        return Optional.ofNullable(store.get(id));
    }

    public List<DocumentEntity> findAll() {
        return List.copyOf(store.values());
    }

    public void deleteById(String id) {
        store.remove(id);
    }

    public int count() {
        return store.size();
    }
}
