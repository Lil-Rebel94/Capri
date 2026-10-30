FROM python:3.12-slim
ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1
WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY capri_brain ./capri_brain
# Knowledge modules live at repository root; include them in the runtime image.
COPY docs/NOVA_NOTES ./docs/NOVA_NOTES
EXPOSE 8787
CMD ["uvicorn", "capri_brain.main:app", "--host", "0.0.0.0", "--port", "8787"]
