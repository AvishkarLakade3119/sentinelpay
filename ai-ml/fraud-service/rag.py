"""Policy retrieval with local embeddings in pgvector. Imports are lazy so tests need neither."""
import os

MODEL = "BAAI/bge-small-en-v1.5"  # 384 dimensions
_embedder = None
_indexed = False

def embed(texts):
    global _embedder
    if _embedder is None:
        from fastembed import TextEmbedding
        _embedder = TextEmbedding(MODEL, cache_dir=os.getenv("MODEL_CACHE"))
    return ["[" + ",".join(str(float(x)) for x in v) + "]" for v in _embedder.embed(texts)]

def search(sections, query):
    global _indexed
    import psycopg
    with psycopg.connect(os.environ["VECTOR_DB_URL"], connect_timeout=2, autocommit=True) as db:
        if not _indexed:
            db.execute("create extension if not exists vector")
            db.execute("create table if not exists policy_chunk "
                       "(source text primary key, title text, body text, embedding vector(384))")
            vectors = embed([f"{title}. {body}" for title, body in sections])
            for (title, body), vector in zip(sections, vectors):
                db.execute("insert into policy_chunk values (%s, %s, %s, %s::vector) on conflict (source) "
                           "do update set title = excluded.title, body = excluded.body, embedding = excluded.embedding",
                           (title.split()[0], title, body.strip(), vector))
            _indexed = True
        q = embed([query])[0]
        source, title, body, similarity = db.execute(
            "select source, title, body, 1 - (embedding <=> %s::vector) from policy_chunk "
            "order by embedding <=> %s::vector limit 1", (q, q)).fetchone()
    return {"source": source, "title": title, "text": body, "method": "pgvector", "similarity": round(similarity, 3)}
