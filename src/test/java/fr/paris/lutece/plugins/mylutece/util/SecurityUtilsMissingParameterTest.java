/*
 * Copyright (c) 2002-2021, City of Paris
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions
 * are met:
 *
 *  1. Redistributions of source code must retain the above copyright notice
 *     and the following disclaimer.
 *
 *  2. Redistributions in binary form must reproduce the above copyright notice
 *     and the following disclaimer in the documentation and/or other materials
 *     provided with the distribution.
 *
 *  3. Neither the name of 'Mairie de Paris' nor 'Lutece' nor the names of its
 *     contributors may be used to endorse or promote products derived from
 *     this software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE
 * ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDERS OR CONTRIBUTORS BE
 * LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR
 * CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF
 * SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS
 * INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN
 * CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
 * POSSIBILITY OF SUCH DAMAGE.
 *
 * License 1.0
 */
package fr.paris.lutece.plugins.mylutece.util;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import fr.paris.lutece.plugins.mylutece.service.IUserParameterService;
import fr.paris.lutece.portal.service.plugin.Plugin;
import fr.paris.lutece.portal.service.plugin.PluginService;
import fr.paris.lutece.test.LuteceTestCase;
import fr.paris.lutece.test.mocks.MockHttpServletRequest;
import fr.paris.lutece.util.ReferenceItem;
import fr.paris.lutece.util.ReferenceList;

/**
 * The security parameters work when the stored parameter force_change_password_reinit (which had no effect) has been removed
 */
public class SecurityUtilsMissingParameterTest extends LuteceTestCase
{
    private static final String PARAMETER = "force_change_password_reinit";

    /**
     * Parameters stored in a map: a missing key gives null, as the DAO of the modules do
     */
    private static final class MapParameterService implements IUserParameterService
    {
        private final Map<String, String> _map = new HashMap<>( );
        private final List<String> _listUpdatedKeys = new ArrayList<>( );

        @Override
        public ReferenceItem findByKey( String strParameterKey, Plugin plugin )
        {
            String strValue = _map.get( strParameterKey );
            if ( strValue == null )
            {
                return null;
            }
            ReferenceItem item = new ReferenceItem( );
            item.setCode( strParameterKey );
            item.setName( strValue );
            item.setChecked( Boolean.valueOf( strValue ) );

            return item;
        }

        @Override
        public ReferenceList findAll( Plugin plugin )
        {
            ReferenceList list = new ReferenceList( );
            _map.forEach( ( k, v ) -> list.addItem( k, v ) );

            return list;
        }

        @Override
        public void update( ReferenceItem userParam, Plugin plugin )
        {
            _listUpdatedKeys.add( userParam.getCode( ) );
            // as an UPDATE statement: a missing row stays missing
            if ( _map.containsKey( userParam.getCode( ) ) )
            {
                _map.put( userParam.getCode( ), userParam.getName( ) );
            }
        }

        @Override
        public boolean isPasswordEncrypted( Plugin plugin )
        {
            return true;
        }

        @Override
        public String getEncryptionAlgorithm( Plugin plugin )
        {
            return "SHA-256";
        }

        @Override
        public int countUserPasswordHistoryFromDate( Timestamp minDate, int nUserId, Plugin plugin )
        {
            return 0;
        }

        @Override
        public List<String> selectUserPasswordHistory( int nUserId, Plugin plugin )
        {
            return new ArrayList<>( );
        }
    }

    @Test
    public void testTheModelIsBuiltWithoutTheParameter( )
    {
        MapParameterService service = new MapParameterService( );
        service._map.put( "use_advanced_security_parameters", "true" );
        service._map.put( "password_minimum_length", "8" );

        Map<String, Object> model = SecurityUtils.checkSecurityParameters( service, new HashMap<>( ), PluginService.getPlugin( "mylutece" ) );

        assertFalse( model.containsKey( PARAMETER ), "the switch without effect is no longer in the model" );
        assertEquals( 8, model.get( "password_minimum_length" ) );
    }

    @Test
    public void testTheParametersAreSavedWithoutTheParameter( )
    {
        MapParameterService service = new MapParameterService( );
        service._map.put( "password_minimum_length", "8" );
        MockHttpServletRequest request = new MockHttpServletRequest( );
        request.addParameter( "password_minimum_length", "10" );
        request.addParameter( PARAMETER, "true" );

        SecurityUtils.updateSecurityParameters( service, request, PluginService.getPlugin( "mylutece" ) );
        SecurityUtils.useAdvancedSecurityParameters( service, PluginService.getPlugin( "mylutece" ) );

        assertEquals( "10", service._map.get( "password_minimum_length" ) );
        assertFalse( service._listUpdatedKeys.contains( PARAMETER ), "the switch without effect is no longer written" );
    }
}
