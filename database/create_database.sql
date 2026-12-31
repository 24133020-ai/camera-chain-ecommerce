-- Chạy trong SSMS / VS Code (extension mssql) trước khi chạy web. Bảng do Hibernate tự tạo.
IF DB_ID(N'CameraChainDB') IS NULL
    CREATE DATABASE CameraChainDB COLLATE Vietnamese_CI_AS;
GO
