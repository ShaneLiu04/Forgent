package com.simon.agentcraft.service.studio;

import com.simon.agentcraft.common.exception.BusinessException;
import com.simon.agentcraft.entity.studio.GeneratedOutput;
import com.simon.agentcraft.mapper.GeneratedOutputMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

class GeneratedOutputServiceTest {

    private GeneratedOutputMapper outputMapper;
    private GeneratedOutputService service;

    @BeforeEach
    void setUp() {
        outputMapper = mock(GeneratedOutputMapper.class);
        service = new GeneratedOutputService(outputMapper);
    }

    private GeneratedOutput owned(long id, long owner) {
        GeneratedOutput o = new GeneratedOutput();
        o.setId(id);
        o.setUserId(owner);
        o.setTitle("报告");
        return o;
    }

    @Test
    void shouldCreateOutputWithGeneratedKey() {
        GeneratedOutput output = new GeneratedOutput();
        output.setTitle("测试报告");
        output.setOutputType("report");
        output.setUserId(999L);
        when(outputMapper.insert(any(GeneratedOutput.class))).thenAnswer(inv -> {
            GeneratedOutput o = inv.getArgument(0);
            o.setId(1L);
            return 1;
        });

        GeneratedOutput created = service.create(output, 7L);

        assertThat(created.getId()).isEqualTo(1L);
        assertThat(created.getOutputKey()).startsWith("out-");
        assertThat(created.getStatus()).isEqualTo("READY");
        assertThat(created.getUserId()).isEqualTo(7L);
    }

    @Test
    void shouldDeleteOwnOutput() {
        when(outputMapper.selectById(1L)).thenReturn(owned(1L, 7L));
        service.delete(1L, 7L);
        verify(outputMapper, times(1)).deleteById(1L);
    }

    @Test
    void shouldNotTouchOtherUsersOutput() {
        when(outputMapper.selectById(1L)).thenReturn(owned(1L, 8L));

        assertThatThrownBy(() -> service.getOwned(1L, 7L)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.update(1L, new GeneratedOutput(), 7L)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.delete(1L, 7L)).isInstanceOf(BusinessException.class);
        verify(outputMapper, never()).deleteById(anyLong());
        verify(outputMapper, never()).updateById(any(GeneratedOutput.class));
    }
}
