# 微服务拆分(4)
product-service:8081 商品; order-service:8082 订单(REST调商品服务); gateway:8080 路由/限流。
拆分原则: 各自数据库, 跨服务只走API, 订单扣库存用最终一致+补偿。本体shop-api为单体练习版。
