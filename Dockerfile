FROM eclipse-temurin:21-jdk
WORKDIR /app
COPY src ./src
COPY lib ./lib
RUN mkdir bin && javac -cp "lib/*" -d bin $(find src -name "*.java")
EXPOSE 8080
CMD ["java", "-cp", "bin:lib/*", "Management.Main"]