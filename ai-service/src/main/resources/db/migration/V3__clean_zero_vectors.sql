-- Dọn dẹp toàn bộ các dòng chứa Zero-Vector (toàn số 0) về NULL để tránh NaN khi tính cosine distance (<=>)
UPDATE tour_embeddings
SET embedding = NULL
WHERE embedding IS NOT NULL
  AND embedding = array_fill(0::real, ARRAY[768])::vector;
