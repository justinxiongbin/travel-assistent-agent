FROM eclipse-temurin:17-jre
LABEL maintainer="xb"

ENV TZ=Asia/Shanghai
ENV JAVA_OPTS="-Xms256m -Xmx512m -XX:+UseG1GC -XX:MaxRAMPercentage=75.0"
ENV PROFILE="prod"

RUN ln -snf /usr/share/zoneinfo/$TZ /etc/localtime && echo $TZ > /etc/timezone

COPY target/travel-assistant-backend-*.jar /travel-assistant-backend.jar

EXPOSE 8000
HEALTHCHECK --interval=30s --timeout=5s --retries=3 CMD wget -qO- http://localhost:8000/actuator/health || exit 1

ENTRYPOINT exec java -server -Dfile.encoding=UTF-8 -Ddefault.client.encoding=UTF-8 ${JAVA_OPTS} -jar /travel-assistant-backend.jar --spring.profiles.active=${PROFILE}
