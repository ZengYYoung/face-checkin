package com.facecheckin.backend.health;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface DatabaseHealthMapper {

    @Select("SELECT 1")
    int ping();
}
