-- 每个服务独立一个库，服务之间禁止跨库访问
CREATE DATABASE IF NOT EXISTS delivery_user     DEFAULT CHARSET utf8mb4 COLLATE utf8mb4_general_ci;
CREATE DATABASE IF NOT EXISTS delivery_merchant DEFAULT CHARSET utf8mb4 COLLATE utf8mb4_general_ci;
CREATE DATABASE IF NOT EXISTS delivery_order    DEFAULT CHARSET utf8mb4 COLLATE utf8mb4_general_ci;
CREATE DATABASE IF NOT EXISTS delivery_rider    DEFAULT CHARSET utf8mb4 COLLATE utf8mb4_general_ci;
CREATE DATABASE IF NOT EXISTS delivery_dispatch DEFAULT CHARSET utf8mb4 COLLATE utf8mb4_general_ci;
