# ===========================================
# Frontend Dockerfile - Multi-stage build
# ===========================================

# Stage 1: Build
FROM node:20-alpine AS builder

WORKDIR /app

# Copy package files for dependency caching
COPY package*.json ./
RUN npm ci

# Copy source code
COPY . .

# Biến VITE_* nhúng vào bundle lúc build (Vite ưu tiên biến môi trường hơn FE/.env). docker-compose.yml truyền vào.
# VITE_API_URL=/ : gọi API cùng origin (http://localhost:5173/api/...), nginx chuyển tiếp tới backend:8080 nên không cần CORS.
# Để trống thì axios.ts rơi về mặc định http://localhost:8081 (BE chạy tay), sai khi chạy trong Docker.
ARG VITE_API_URL=/
ARG VITE_API_MOCK=false
ARG VITE_API_MOCK_ONLY=
ARG VITE_GOOGLE_CLIENT_ID=
ARG VITE_CLOUDINARY_CLOUD_NAME=
ARG VITE_CLOUDINARY_UPLOAD_PRESET=
ENV VITE_API_URL=$VITE_API_URL \
    VITE_API_MOCK=$VITE_API_MOCK \
    VITE_API_MOCK_ONLY=$VITE_API_MOCK_ONLY \
    VITE_GOOGLE_CLIENT_ID=$VITE_GOOGLE_CLIENT_ID \
    VITE_CLOUDINARY_CLOUD_NAME=$VITE_CLOUDINARY_CLOUD_NAME \
    VITE_CLOUDINARY_UPLOAD_PRESET=$VITE_CLOUDINARY_UPLOAD_PRESET

# Build for production
RUN npm run build

# Stage 2: Runtime - Nginx
FROM nginx:alpine

# Copy built assets
COPY --from=builder /app/dist /usr/share/nginx/html

# Copy nginx config
COPY nginx.conf /etc/nginx/conf.d/default.conf

# Expose port
EXPOSE 5173

# Start nginx
CMD ["nginx", "-g", "daemon off;"]
