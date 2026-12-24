import { BrowserRouter, Link, Route, Routes } from 'react-router'
import Home from './pages/Home'
import Movie from './pages/Movie'

export default function App() {
  return (
    <BrowserRouter>
      <header><Link to="/">Ticketbook</Link></header>
      <main>
        <Routes>
          <Route path="/" element={<Home />} />
          <Route path="/movies/:movieId" element={<Movie />} />
          <Route path="*" element={<p>Page not found.</p>} />
        </Routes>
      </main>
    </BrowserRouter>
  )
}