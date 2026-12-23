# Construit depuis la racine du depot :
#   docker build -f Frontend/Dockerfile -t campusride-frontend .
FROM nginx:1.29-alpine
COPY Frontend/nginx.conf /etc/nginx/conf.d/default.conf
COPY Frontend/public /usr/share/nginx/html
EXPOSE 80
