/*
 * Copyright (c) 2002-2026, City of Paris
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
package fr.paris.lutece.plugins.mylutece.authentication;

import java.lang.reflect.Field;
import java.security.SecureRandom;

import javax.security.auth.login.FailedLoginException;
import javax.security.auth.login.LoginException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import fr.paris.lutece.plugins.mylutece.authentication.logs.ConnectionLog;
import fr.paris.lutece.plugins.mylutece.authentication.logs.ConnectionLogHome;
import fr.paris.lutece.plugins.mylutece.service.MyLutecePlugin;
import fr.paris.lutece.plugins.mylutece.service.MyLuteceUserService;
import fr.paris.lutece.plugins.mylutece.web.MyLuteceApp;
import fr.paris.lutece.portal.service.plugin.PluginService;
import fr.paris.lutece.portal.service.security.LoginRedirectException;
import fr.paris.lutece.portal.service.security.LuteceAuthentication;
import fr.paris.lutece.portal.service.security.LuteceUser;
import fr.paris.lutece.portal.service.security.SecurityService;
import fr.paris.lutece.test.LuteceTestCase;
import fr.paris.lutece.test.mocks.MockHttpServletRequest;
import jakarta.servlet.http.HttpServletRequest;

/**
 * An authentication that returns no user (an anonymous visitor of a delegated authentication) is not a NullPointerException, and is not a refused
 * login: the connection log and the lock that reads it are left untouched. A real refusal is still logged.
 */
public class AbstractAuthenticationNullUserTest extends LuteceTestCase
{
    private Field _fieldAuthentication;
    private Object _originalAuthentication;

    /**
     * An authentication whose processLogin returns no user, as a delegated authentication does for an anonymous request, or refuses the login
     */
    private static class TestAuthentication extends PortalAuthentication
    {
        private final boolean _bRefuse;

        TestAuthentication( boolean bRefuse )
        {
            _bRefuse = bRefuse;
        }

        @Override
        protected LuteceUser processLogin( String strUsername, String strPassword, HttpServletRequest request ) throws LoginException
        {
            if ( _bRefuse )
            {
                throw new FailedLoginException( );
            }

            return null;
        }

        @Override
        public String getAuthServiceName( )
        {
            return "junit";
        }

        @Override
        public String getAuthType( HttpServletRequest request )
        {
            return "junit";
        }

        @Override
        public void logout( LuteceUser user )
        {
        }

        @Override
        public LuteceUser getAnonymousUser( )
        {
            return null;
        }

        @Override
        public String getName( )
        {
            return "junit";
        }

        @Override
        public String getPluginName( )
        {
            return MyLutecePlugin.PLUGIN_NAME;
        }
    }

    @BeforeEach
    public void keepAuthentication( ) throws Exception
    {
        _fieldAuthentication = SecurityService.class.getDeclaredField( "_authenticationService" );
        _fieldAuthentication.setAccessible( true );
        _originalAuthentication = _fieldAuthentication.get( null );
    }

    @AfterEach
    public void restoreAuthentication( ) throws Exception
    {
        _fieldAuthentication.set( null, _originalAuthentication );
    }

    @Test
    public void testLoginWithoutUserIsNotARefusedLogin( )
    {
        Throwable thrown = null;
        try
        {
            new TestAuthentication( false ).login( "junit", "junit", new MockHttpServletRequest( ) );
        }
        catch( LoginException | LoginRedirectException | RuntimeException e )
        {
            thrown = e;
        }
        assertTrue( "expected a LoginException, got " + thrown, thrown instanceof LoginException );
        assertFalse( "no user is not a refused login", thrown instanceof FailedLoginException );
    }

    @Test
    public void testProvideUserExternalInfosWithoutUser( )
    {
        MyLuteceUserService.provideUserExternalInfos( null );
    }

    @Test
    public void testDoLoginWithoutUserLeavesTheConnectionLogUntouched( ) throws Exception
    {
        assertEquals( 0, doLoginAndCountFailures( new TestAuthentication( false ) ), "no failure logged when no authentication took place" );
    }

    @Test
    public void testDoLoginRefusedIsLogged( ) throws Exception
    {
        assertEquals( 1, doLoginAndCountFailures( new TestAuthentication( true ) ), "a refused login is logged" );
    }

    /**
     * Posts a login to MyLuteceApp.doLogin with the given authentication
     *
     * @return the number of failures logged for the login and for the address of the request
     */
    private int doLoginAndCountFailures( LuteceAuthentication authentication ) throws Exception
    {
        _fieldAuthentication.set( null, authentication );
        SecureRandom random = new SecureRandom( );
        String strLogin = "junit_" + Math.abs( random.nextLong( ) );
        String strIp = "10." + random.nextInt( 200 ) + "." + random.nextInt( 200 ) + "." + random.nextInt( 200 );

        MockHttpServletRequest request = new MockHttpServletRequest( );
        request.setRemoteAddr( strIp );
        request.setParameter( "username", strLogin );
        request.setParameter( "password", "junit" );

        String strUrl = new MyLuteceApp( ).doLogin( request );
        assertTrue( strUrl, strUrl.contains( MyLuteceApp.getLoginPageUrl( ) ) && strUrl.contains( "error=" ) );

        ConnectionLog query = new ConnectionLog( );
        query.setLogin( strLogin );
        query.setIpAddress( strIp );
        int nByLogin = ConnectionLogHome.getLoginErrorsByLogin( query, 10, PluginService.getPlugin( MyLutecePlugin.PLUGIN_NAME ) );
        int nByIp = ConnectionLogHome.getLoginErrors( query, 10, PluginService.getPlugin( MyLutecePlugin.PLUGIN_NAME ) );
        assertEquals( nByLogin, nByIp, "the same failures per login and per address" );

        return nByLogin;
    }
}
