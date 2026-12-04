FROM python:3.12-slim

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    PIP_NO_CACHE_DIR=1

WORKDIR /app

COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt \
    && groupadd --system capri \
    && useradd --system --gid capri --home-dir /app capri

COPY capri_brain ./capri_brain

USER capri
EXPOSE 8787

HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
    CMD python -c "from urllib.request import urlopen; urlopen('http://127.0.0.1:8787/health', timeout=3)"

CMD ["uvicorn", "capri_brain.main:app", "--host", "0.0.0.0", "--port", "8787"]
