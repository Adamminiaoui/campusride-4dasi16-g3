# Construit depuis la racine du depot :
#   docker build -f Backend/recommendation-service/Dockerfile -t campusride-recommendation-service .
FROM python:3.12-slim
WORKDIR /app
COPY Backend/recommendation-service/requirements.txt ./
RUN pip install --no-cache-dir -r requirements.txt
RUN useradd --system --uid 10001 campusride && mkdir /logs && chown campusride /logs
COPY Backend/recommendation-service/*.py ./
USER campusride
VOLUME /logs
EXPOSE 8088
CMD ["sh", "-c", "exec uvicorn app:app --host 0.0.0.0 --port ${PORT:-8088}"]
