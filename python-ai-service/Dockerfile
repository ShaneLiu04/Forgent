FROM python:3.11-slim

WORKDIR /app

# 安装系统依赖（Tesseract OCR + 图像处理库）
RUN apt-get update && apt-get install -y \
    tesseract-ocr \
    tesseract-ocr-chi-sim \
    libglib2.0-0 \
    libsm6 \
    libxext6 \
    libxrender-dev \
    libgomp1 \
    && rm -rf /var/lib/apt/lists/*

# 复制依赖文件并安装 Python 包
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

# 复制应用代码
COPY app/ ./app/

# 暴露 gRPC 和 HTTP 端口
EXPOSE 50051 8080

# 启动命令：同时启动 gRPC 和 FastAPI 服务
CMD ["python", "-m", "app.main"]
