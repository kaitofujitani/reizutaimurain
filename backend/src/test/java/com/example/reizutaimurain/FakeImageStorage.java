package com.example.reizutaimurain;

import com.example.reizutaimurain.storage.ImageStorage;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * テスト用の画像の保存先。S3 につながず、保存した画像をメモリーに持つ（docs/api.md「1.2」）。
 * 保存・削除をわざと失敗させて、失敗したときの動きを確かめられる
 */
public class FakeImageStorage implements ImageStorage {

    /** オブジェクトキー → 中身 */
    private final Map<String, byte[]> objects = new ConcurrentHashMap<>();
    private final Map<String, String> contentTypes = new ConcurrentHashMap<>();
    /** 0 より大きければ、その回数目の保存で失敗する */
    private final AtomicInteger failOnPut = new AtomicInteger();
    private final AtomicInteger puts = new AtomicInteger();
    private final AtomicBoolean failOnDelete = new AtomicBoolean();
    /** failOnPut を呼んでから保存に成功したキー */
    private final List<String> savedKeys = new CopyOnWriteArrayList<>();

    @Override
    public void put(String key, byte[] bytes, String contentType) {
        if (puts.incrementAndGet() == failOnPut.get()) {
            throw new IllegalStateException("put failed (test)");
        }
        objects.put(key, bytes);
        contentTypes.put(key, contentType);
        savedKeys.add(key);
    }

    @Override
    public void delete(Collection<String> keys) {
        if (failOnDelete.get()) {
            throw new IllegalStateException("delete failed (test)");
        }
        keys.forEach(key -> {
            objects.remove(key);
            contentTypes.remove(key);
        });
    }

    @Override
    public String url(String key) {
        return "https://images.example.test/" + key + "?signed";
    }

    public boolean has(String key) {
        return objects.containsKey(key);
    }

    public byte[] get(String key) {
        return objects.get(key);
    }

    public String contentType(String key) {
        return contentTypes.get(key);
    }

    /** これからの n 回目の保存で失敗させる */
    public void failOnPut(int n) {
        puts.set(0);
        savedKeys.clear();
        failOnPut.set(n);
    }

    /** failOnPut を呼んでから保存に成功したキー（あとで消されたものも含む） */
    public List<String> savedKeys() {
        return List.copyOf(savedKeys);
    }

    public void failOnDelete(boolean fail) {
        failOnDelete.set(fail);
    }

    /** 失敗の設定を元に戻す（テストごとに呼ぶ） */
    public void reset() {
        failOnPut.set(0);
        puts.set(0);
        failOnDelete.set(false);
    }
}
