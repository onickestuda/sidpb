package com.nca.sistema_miiase_app.dto.submission;

import com.nca.sistema_miiase_app.domain.entity.Usuario;
import com.nca.sistema_miiase_app.domain.entity.UsuarioRole;

// Nunca serializar a entidade Usuario com suas credenciais nos endpoints de curadoria.
// "code" e o codigo publico numerico (6 digitos), unico e imutavel; "role" e o perfil atual,
// usado pela interface para montar o prefixo (ADM-/CUR-/USR-). Distingue homonimos sem expor e-mail.
public record PersonDto(Integer id, String name, String code, UsuarioRole role) {

    public static PersonDto of(Usuario user) {
        return user == null ? null : new PersonDto(user.getId(), user.getNome(), user.getCodigoPublico(), user.getRole());
    }

    /** Curators are identified only by their public code, never by name (privacy of who reviewed). */
    public static PersonDto codeOnly(Usuario user) {
        return user == null ? null : new PersonDto(user.getId(), null, user.getCodigoPublico(), user.getRole());
    }
}
