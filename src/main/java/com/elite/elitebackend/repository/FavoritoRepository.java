package com.elite.elitebackend.repository;

import com.elite.elitebackend.model.Favorito;
import com.elite.elitebackend.model.Producto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface FavoritoRepository
        extends JpaRepository<Favorito, Integer> {

    @Query("""
            SELECT f.producto
            FROM Favorito f
            WHERE f.usuario.id = :idUsuario
            ORDER BY f.id DESC
            """)
    List<Producto> listarProductosFavoritos(
            @Param("idUsuario") Integer idUsuario
    );

    boolean existsByUsuario_IdAndProducto_Id(
            Integer idUsuario,
            Integer idProducto
    );

    void deleteByUsuario_IdAndProducto_Id(
            Integer idUsuario,
            Integer idProducto
    );
}