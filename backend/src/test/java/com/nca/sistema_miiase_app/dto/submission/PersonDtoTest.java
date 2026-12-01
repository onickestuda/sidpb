package com.nca.sistema_miiase_app.dto.submission;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import com.nca.sistema_miiase_app.domain.entity.Usuario;
import com.nca.sistema_miiase_app.domain.entity.UsuarioRole;

class PersonDtoTest {
    private static Usuario user(Integer id, String name, String code, UsuarioRole role) {
        Usuario user = new Usuario();
        user.setId(id); user.setNome(name); user.setCodigoPublico(code); user.setRole(role);
        return user;
    }

    @Test void levaOCodigoNumericoGravadoEOPerfilAtual() {
        PersonDto person = PersonDto.of(user(7, "Maria", "482910", UsuarioRole.USER));
        assertEquals("482910", person.code());
        assertEquals(UsuarioRole.USER, person.role());
        assertEquals("Maria", person.name());
        assertNull(PersonDto.of(null));
    }

    @Test void curadorApareceSoPeloCodigoEPerfil() {
        PersonDto curator = PersonDto.codeOnly(user(7, "Maria", "482910", UsuarioRole.CURATOR));
        assertNull(curator.name());
        assertEquals("482910", curator.code());
        assertEquals(UsuarioRole.CURATOR, curator.role());
        assertNull(PersonDto.codeOnly(null));
    }
}
