USE DIPAC;

DROP PROCEDURE IF EXISTS migrar_carrito_por_usuario;
DELIMITER //
CREATE PROCEDURE migrar_carrito_por_usuario()
BEGIN
  DECLARE tiene_id_carrito INT DEFAULT 0;
  DECLARE filas_carrito BIGINT DEFAULT 0;

  SELECT COUNT(*) INTO tiene_id_carrito
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'carrito_compra'
    AND COLUMN_NAME = 'id_carrito';

  IF tiene_id_carrito = 0 THEN
    SELECT COUNT(*) INTO filas_carrito FROM carrito_compra;
    IF filas_carrito > 0 THEN
      SIGNAL SQLSTATE '45000'
        SET MESSAGE_TEXT = 'El carrito global tiene artículos. Asigna esos artículos a una cuenta o vacía el carrito y restaura el inventario antes de migrar.';
    END IF;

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

    DROP TABLE carrito_compra;

    CREATE TABLE carrito_compra (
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
  END IF;
END//
DELIMITER ;

CALL migrar_carrito_por_usuario();
DROP PROCEDURE migrar_carrito_por_usuario;
