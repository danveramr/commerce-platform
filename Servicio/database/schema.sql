CREATE DATABASE IF NOT EXISTS DIPAC
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE DIPAC;

CREATE TABLE IF NOT EXISTS articulos (
  id_articulo INT NOT NULL AUTO_INCREMENT,
  nombre VARCHAR(255) NOT NULL,
  descripcion TEXT NOT NULL,
  precio DECIMAL(10, 2) NOT NULL,
  cantidad INT NOT NULL DEFAULT 0,
  PRIMARY KEY (id_articulo)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS fotos_articulos (
  id_foto INT NOT NULL AUTO_INCREMENT,
  foto LONGBLOB NOT NULL,
  id_articulo INT NOT NULL,
  PRIMARY KEY (id_foto),
  UNIQUE KEY uq_fotos_articulo (id_articulo),
  CONSTRAINT fk_fotos_articulo
    FOREIGN KEY (id_articulo) REFERENCES articulos (id_articulo)
    ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS usuarios (
  id INT NOT NULL AUTO_INCREMENT,
  nombre VARCHAR(100) NOT NULL,
  apellido VARCHAR(100) NOT NULL,
  correo VARCHAR(150) NOT NULL,
  `password` VARCHAR(255) NOT NULL,
  fecha_registro TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uq_usuarios_correo (correo)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS carritos (
  id_carrito INT NOT NULL AUTO_INCREMENT,
  usuario_id INT NOT NULL,
  fecha_creacion TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id_carrito),
  UNIQUE KEY uq_carrito_usuario (usuario_id),
  CONSTRAINT fk_carrito_usuario
    FOREIGN KEY (usuario_id) REFERENCES usuarios (id)
    ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS carrito_compra (
  id_carrito INT NOT NULL,
  id_articulo INT NOT NULL,
  cantidad INT NOT NULL,
  PRIMARY KEY (id_carrito, id_articulo),
  KEY fk_articulo_carrito (id_articulo),
  CONSTRAINT fk_articulo_carrito
    FOREIGN KEY (id_articulo) REFERENCES articulos (id_articulo)
    ON DELETE CASCADE,
  CONSTRAINT fk_carrito_compra
    FOREIGN KEY (id_carrito) REFERENCES carritos (id_carrito)
    ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS tokens_verificacion (
  id BIGINT NOT NULL AUTO_INCREMENT,
  usuario_id INT NOT NULL,
  token_hash CHAR(64) NOT NULL,
  fecha_expiracion DATETIME NOT NULL,
  fecha_creacion TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  fecha_uso DATETIME NULL,
  intentos TINYINT UNSIGNED NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  UNIQUE KEY uq_verificacion_token_hash (token_hash),
  KEY idx_verificacion_usuario (usuario_id),
  CONSTRAINT fk_verificacion_usuario
    FOREIGN KEY (usuario_id) REFERENCES usuarios (id)
    ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS tokens_recuperacion (
  id BIGINT NOT NULL AUTO_INCREMENT,
  usuario_id INT NOT NULL,
  token_hash CHAR(64) NOT NULL,
  fecha_expiracion DATETIME NOT NULL,
  fecha_creacion TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  fecha_uso DATETIME NULL,
  intentos TINYINT UNSIGNED NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  UNIQUE KEY uq_recuperacion_token_hash (token_hash),
  KEY idx_recuperacion_usuario (usuario_id),
  CONSTRAINT fk_recuperacion_usuario
    FOREIGN KEY (usuario_id) REFERENCES usuarios (id)
    ON DELETE CASCADE
) ENGINE=InnoDB;
