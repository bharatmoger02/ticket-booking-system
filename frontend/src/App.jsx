import { BrowserRouter, Link, Route, Routes, useLocation, useNavigate } from 'react-router'
import Home from './pages/Home'
import Login from './pages/Login'
import Movie from './pages/Movie'
import Show from './pages/Show'
import Booking from './pages/Booking'
import Bookings from './pages/Bookings'
import CheckIn from './pages/CheckIn'
import { currentRole } from './api'
import Admin from './pages/Admin'
import Cinemas from './pages/Cinemas'

function Header() {
  const location = useLocation()           // re-renders on every page change, so it notices a login
  const navigate = useNavigate()
  const loggedIn = localStorage.getItem('token') !== null
  const onLoginPage = ['/login', '/register'].includes(location.pathname)

  function logOut() {
    localStorage.removeItem('token')
    navigate('/', { state: { loggedOut: true } })
  }

  return (
    <header>
      <Link to="/">Ticketbook</Link>
       {loggedIn && (
        <nav>
          {currentRole() === 'ADMIN' && <Link to="/admin">Admin</Link>}
          {['STAFF', 'ADMIN'].includes(currentRole()) && <Link to="/check-in">Check in</Link>}
          <Link to="/bookings">My bookings</Link>
          <button onClick={logOut}>Log out</button>
        </nav>
      )}
      {!loggedIn && !onLoginPage &&
        <Link to="/login" state={{ back: location.pathname + location.search }}>Log in</Link>}
    </header>
  )
}

export default function App() {
  return (
    <BrowserRouter>
      <Header />
      <main>
        <Routes>
          <Route path="/" element={<Home />} />
          <Route path="/movies/:movieId" element={<Movie />} />
          <Route path="/shows/:showId" element={<Show />} />
          <Route path="/login" element={<Login key="login" />} />
          <Route path="/register" element={<Login key="register" register />} />
          <Route path="/bookings/:bookingId" element={<Booking />} />
          <Route path="/bookings" element={<Bookings />} />
          <Route path="/check-in" element={<CheckIn />} />
          <Route path="/admin" element={<Admin />} />
          <Route path="/admin/cinemas" element={<Cinemas />} />
          <Route path="*" element={<p>Page not found.</p>} />
        </Routes>
      </main>
    </BrowserRouter>
  )
}