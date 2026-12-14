import { createRoot } from 'react-dom/client'
import { BrowserRouter } from 'react-router-dom'
import App from './App'
import { AuthProvider } from './auth'
import { I18nProvider } from './i18n'
import { NotificationProvider } from './shared/components/Notification'
import { ColorModeProvider } from './theme'
import '@fontsource-variable/public-sans';
import 'simplebar-react/dist/simplebar.min.css';
import './styles.css'

createRoot(document.getElementById('app')!).render(<ColorModeProvider><I18nProvider><NotificationProvider><BrowserRouter><AuthProvider><App /></AuthProvider></BrowserRouter></NotificationProvider></I18nProvider></ColorModeProvider>)
